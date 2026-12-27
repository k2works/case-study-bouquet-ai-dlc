package bouquet.web;

import bouquet.shared.ServiceFlag;
import java.util.List;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

/** 共通の入口のフィルターの登録。すべての要求が、最初にここを 1 回だけ通る。 */
@Configuration
class WebConfiguration {

  @Bean
  FilterRegistrationBean<EntryFilter> entryFilter(
      RequestLog requestLog,
      List<Area> areas,
      @org.springframework.beans.factory.annotation.Value("${bouquet.web.host-suffixes:}")
          List<String> hostSuffixes) {
    var registration =
        new FilterRegistrationBean<>(
            new EntryFilter(
                requestLog, areas, hostSuffixes.stream().filter(s -> !s.isBlank()).toList()));
    registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
    return registration;
  }

  /** 休止の間、すべての入口を断る。守りのヘッダーと記録の入口の後、Spring Security の前。 */
  @Bean
  FilterRegistrationBean<ServiceStateFilter> serviceStateFilter(ServiceFlag flag) {
    var registration = new FilterRegistrationBean<>(new ServiceStateFilter(flag));
    registration.setOrder(ServiceStateFilter.ORDER);
    return registration;
  }
}
