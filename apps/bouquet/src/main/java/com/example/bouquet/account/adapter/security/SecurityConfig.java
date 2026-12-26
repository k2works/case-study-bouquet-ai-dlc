package com.example.bouquet.account.adapter.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;

/**
 * 認証・認可の設定（ADR-0007）
 *
 * <p>ログインとスタイルシートのほかは、すべて認証を要する。認証はパスワード（1 段階目）と OTP（2 段階目）の
 * 二段階。画面へのアクセスは、ロールで制限する（画面単位）。URL とロールの対応は、ここにまとめる。
 * セッションは、サーバー側に持つ（ログイン時にセッション ID を作り直す）。CSRF の対策は有効のまま。
 */
@Configuration
@EnableWebSecurity
class SecurityConfig {

    private static final String OWNER = "OWNER";
    private static final String ORDER_STAFF = "ORDER_STAFF";
    private static final String PROCUREMENT_STAFF = "PROCUREMENT_STAFF";
    private static final String FLORIST = "FLORIST";
    private static final String CUSTOMER = "CUSTOMER";

    @Bean
    SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, SecurityContextRepository repository,
                                            AuditLogoutHandler logoutHandler, LoginAttemptLimiter limiter)
            throws Exception {
        AuthenticationSuccessHandler toSecondStep = (request, response, authentication) -> {
            // セッション固定の防止。パスワードの確認で、セッション ID を作り直す（OTP の確認でも、もう一度作り直す）
            if (request.getSession(false) != null) {
                request.changeSessionId();
            }
            response.sendRedirect(request.getContextPath() + (isOtpEnabled(authentication)
                    ? "/login/otp" : "/login/otp/enroll"));
        };
        // 失敗は送信元ごとに数える（ロックを使った妨害の対策。H4）。認証の失敗は例外にせず、ここで結果として扱う
        AuthenticationFailureHandler countFailure = (request, response, exception) -> {
            limiter.recordFailure(request.getRemoteAddr());
            response.sendRedirect(request.getContextPath() + "/login?error");
        };
        http
                .addFilterBefore(new LoginThrottleFilter(limiter), UsernamePasswordAuthenticationFilter.class)
                .securityContext(context -> context.securityContextRepository(repository))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/css/**", "/error", "/login", "/register").permitAll()
                        .requestMatchers("/login/otp", "/login/otp/**", "/login/recovery")
                        .hasAuthority(AccountPrincipal.PRE_AUTH)
                        .requestMatchers("/admin/items/**", "/admin/products/**", "/admin/suppliers/**",
                                "/admin/stock/**")
                        .hasAnyRole(OWNER, PROCUREMENT_STAFF, FLORIST)
                        .requestMatchers("/admin/purchase-orders/**").hasAnyRole(OWNER, PROCUREMENT_STAFF)
                        .requestMatchers("/admin/orders/**").hasAnyRole(OWNER, ORDER_STAFF)
                        .requestMatchers("/admin/customers/**").hasAnyRole(OWNER, ORDER_STAFF)
                        .requestMatchers("/admin/date-change-requests/**").hasAnyRole(OWNER, ORDER_STAFF)
                        .requestMatchers("/admin/shipments/**").hasAnyRole(OWNER, FLORIST)
                        .requestMatchers("/admin/accounts/**").hasRole(OWNER)
                        .requestMatchers("/shop/**").hasRole(CUSTOMER)
                        .requestMatchers("/").hasAnyRole(OWNER, ORDER_STAFF, PROCUREMENT_STAFF, FLORIST, CUSTOMER)
                        .anyRequest().denyAll())
                .formLogin(form -> form
                        .loginPage("/login")
                        .loginProcessingUrl("/login")
                        .usernameParameter("loginId")
                        .passwordParameter("password")
                        .successHandler(toSecondStep)
                        .failureHandler(countFailure))
                .logout(logout -> logout
                        .logoutUrl("/logout")
                        .addLogoutHandler(logoutHandler)
                        .logoutSuccessUrl("/login?logout"))
                .exceptionHandling(handling -> handling.accessDeniedHandler((request, response, denied) -> {
                    Authentication current = SecurityContextHolder.getContext().getAuthentication();
                    if (current != null && current.getAuthorities().stream()
                            .anyMatch(a -> AccountPrincipal.PRE_AUTH.equals(a.getAuthority()))) {
                        // OTP の確認の前は、業務の画面ではなく OTP の画面へ戻す
                        response.sendRedirect(request.getContextPath() + "/login/otp");
                        return;
                    }
                    response.sendError(403);
                }));
        return http.build();
    }

    private static boolean isOtpEnabled(Authentication authentication) {
        return authentication.getPrincipal() instanceof AccountPrincipal principal && principal.otpEnabled();
    }
}
