package bouquet.shared;

import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** どの部品も使うもの。 */
@Configuration
class SharedConfiguration {

  /** 本当の時刻。ログインの期限と記録の日時は、必ずこれを使う。 */
  @Bean
  Clock clock() {
    return Clock.systemUTC();
  }

  @Bean
  BusinessCalendar businessCalendar(
      Clock clock, @Value("${bouquet.business-date}") String businessDate) {
    return new BusinessCalendar(clock, businessDate);
  }
}
