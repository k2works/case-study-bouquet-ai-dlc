package bouquet.staffweb;

import bouquet.accounts.Accounts;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CsrfFilter;

/** 社内の画面の組み立て。要求は、入口、合言葉、ログインの関門、画面の順に通る。 */
@Configuration
@EnableWebSecurity
class StaffWebConfiguration {

  @Bean
  FilterRegistrationBean<EntryFilter> entryFilter(RequestLog requestLog) {
    var registration = new FilterRegistrationBean<>(new EntryFilter(requestLog));
    registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
    return registration;
  }

  @Bean
  StaffIdentifier staffIdentifier(Accounts accounts) {
    return accounts::identifyStaff;
  }

  /** Spring Security からは合言葉だけを使う。ログインの状態は accounts が持つ。 */
  @Bean
  SecurityFilterChain staffSecurity(
      HttpSecurity http,
      StaffIdentifier identifier,
      Accounts accounts,
      StaffCookies cookies,
      ReturnPath returnPath)
      throws Exception {
    return http.csrf(csrf -> csrf.csrfTokenRepository(cookies.csrfTokens()))
        .sessionManagement(
            session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        // 守りのヘッダーは、失敗の画面にも同じものを付けるため、入口で付ける。
        .headers(AbstractHttpConfigurer::disable)
        .logout(AbstractHttpConfigurer::disable)
        .requestCache(AbstractHttpConfigurer::disable)
        .anonymous(AbstractHttpConfigurer::disable)
        .exceptionHandling(handling ->
            handling.accessDeniedHandler((request, response, denied) -> {
              RequestFacts.refuse(request, "wrong-csrf-token");
              var isLogin = request.getServletPath().equals(StaffGateFilter.LOGIN);
              if (!isLogin && cookies.readSession(request).isEmpty()) {
                // 別の画面でログアウトした後は、合言葉もない。操作は行わず、ログインを求める。
                StaffGateFilter.requireLogin(request, response);
              } else {
                Failure.REJECTED.send(request, response);
              }
            }))
        .addFilterAfter(
            new StaffGateFilter(identifier, accounts, cookies, returnPath), CsrfFilter.class)
        .build();
  }

  /** U1 が持つ画面を、共通の枠に登録する（K11）。 */
  @Bean
  StaffWebRegistry staffWebRegistry() {
    var registry = new StaffWebRegistry();
    registry.registerMenuItem(new StaffWebRegistry.MenuItem("基本情報", ReturnPath.HOME, 70, false));
    registry.registerBasicInfoTab(new StaffWebRegistry.BasicInfoTab("商品", "products", 10));
    registry.registerBasicInfoTab(new StaffWebRegistry.BasicInfoTab("単品", "items", 20));
    registry.registerBasicInfoTab(new StaffWebRegistry.BasicInfoTab("仕入先", "suppliers", 30));
    return registry;
  }
}
