package bouquet.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u1")
@DisplayName("業務の日付（BR5.9、NFR15.1）")
class BusinessCalendarTest {
  private static final ZoneId LOS_ANGELES = ZoneId.of("America/Los_Angeles");

  @Test
  @DisplayName("時計の地域が日本でなくても、日本時間の 0 時で次の日に変わる")
  void changesAtMidnightInJapan() {
    var beforeMidnight = Clock.fixed(Instant.parse("2026-04-01T14:59:59Z"), LOS_ANGELES);
    var midnight = Clock.fixed(Instant.parse("2026-04-01T15:00:00Z"), LOS_ANGELES);

    assertThat(new BusinessCalendar(beforeMidnight, "").today())
        .isEqualTo(LocalDate.of(2026, 4, 1));
    assertThat(new BusinessCalendar(midnight, "").today()).isEqualTo(LocalDate.of(2026, 4, 2));
  }

  @Test
  @DisplayName("日付を指定して起動したら、その日付を使い、指定したことが分かる")
  void usesSpecifiedDate() {
    var calendar =
        new BusinessCalendar(
            Clock.fixed(Instant.parse("2026-12-19T00:00:00Z"), LOS_ANGELES), "2026-04-01");

    assertThat(calendar.today()).isEqualTo(LocalDate.of(2026, 4, 1));
    assertThat(calendar.isSpecified()).isTrue();
  }

  @Test
  @DisplayName("指定した日付が正しくなければ、理由を示して作らない")
  void rejectsInvalidDate() {
    assertThatThrownBy(() -> new BusinessCalendar(Clock.systemUTC(), "2026-02-30"))
        .isInstanceOf(StartupException.class)
        .hasMessageContaining("BUSINESS_DATE")
        .hasMessageContaining("2026-04-01");
  }
}
