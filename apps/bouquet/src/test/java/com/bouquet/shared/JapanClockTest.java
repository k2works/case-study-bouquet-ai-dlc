package com.bouquet.shared;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.InstantSource;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.TimeZone;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** パソコンの時間帯が協定世界時でも、日本時間の日付を返すことを確かめます（BR1.3、NFR9.1）。 */
@Tag("u1")
class JapanClockTest {

  private final TimeZone original = TimeZone.getDefault();

  @BeforeEach
  void 協定世界時にする() {
    TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
  }

  @AfterEach
  void 時間帯を戻す() {
    TimeZone.setDefault(original);
  }

  @ParameterizedTest
  @CsvSource({
    "2026-12-21T14:59:59Z, 2026-12-21", // 日本時間の 23:59:59
    "2026-12-21T15:00:00Z, 2026-12-22" // 日本時間の 0:00:00
  })
  void 日本時間の_0_時で日付が変わる(Instant instant, LocalDate expected) {
    JapanClock clock = new JapanClock(InstantSource.fixed(instant));

    assertThat(clock.now().toLocalDate()).isEqualTo(expected);
    assertThat(clock.now().getOffset()).isEqualTo(ZoneOffset.ofHours(9));
  }
}
