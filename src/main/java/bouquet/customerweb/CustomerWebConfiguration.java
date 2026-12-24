package bouquet.customerweb;

import bouquet.accounts.CustomerAccounts;
import bouquet.web.RequestFacts;
import bouquet.web.SafeReturn;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CsrfFilter;

/** 得意先の画面の組み立て。/shop の下だけを受け持ち、社内の鎖（Order 2）より先に当たる。要求は、入口、合言葉、ログインの関門、画面の順に通る。 */
@Configuration
class CustomerWebConfiguration {

  @Bean
  @Order(1)
  SecurityFilterChain customerSecurity(
      HttpSecurity http, CustomerAccounts accounts, CustomerCookies cookies, SafeReturn safeReturn)
      throws Exception {
    return http.securityMatcher(CustomerPaths.ROOT, CustomerPaths.ROOT + "/**")
        .csrf(csrf -> csrf.csrfTokenRepository(cookies.csrfTokens()))
        .sessionManagement(
            session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .headers(AbstractHttpConfigurer::disable)
        .logout(AbstractHttpConfigurer::disable)
        .requestCache(AbstractHttpConfigurer::disable)
        .anonymous(AbstractHttpConfigurer::disable)
        .exceptionHandling(handling ->
            handling.accessDeniedHandler((request, response, denied) -> {
              RequestFacts.refuse(request, "wrong-csrf-token");
              var isOpen =
                  request.getServletPath().equals(CustomerPaths.LOGIN)
                      || request.getServletPath().equals(CustomerPaths.REGISTER);
              if (!isOpen && cookies.readSession(request).isEmpty()) {
                CustomerGateFilter.requireLogin(request, response);
              } else {
                CustomerFailure.REJECTED.send(request, response, CustomerFailure.REJECTED.status());
              }
            }))
        .addFilterAfter(new CustomerGateFilter(accounts, cookies, safeReturn), CsrfFilter.class)
        .build();
  }
}
