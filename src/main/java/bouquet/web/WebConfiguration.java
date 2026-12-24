package bouquet.web;

import java.util.List;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

/** 共通の入口のフィルターの登録。すべての要求が、最初にここを 1 回だけ通る。 */
@Configuration
class WebConfiguration {

  @Bean
  FilterRegistrationBean<EntryFilter> entryFilter(RequestLog requestLog, List<Area> areas) {
    var registration = new FilterRegistrationBean<>(new EntryFilter(requestLog, areas));
    registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
    return registration;
  }
}
