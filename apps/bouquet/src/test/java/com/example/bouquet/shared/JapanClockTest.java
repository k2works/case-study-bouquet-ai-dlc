package com.example.bouquet.shared;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u1")
@DisplayName("日本時間の時計")
class JapanClockTest {

  @Test
  @DisplayName("PC の地域の設定が違っても、日本時間で秒まで返す")
  void readsJapanTimeInSeconds() {
    Clock newYork =
        Clock.fixed(Instant.parse("2026-12-31T15:00:00.987Z"), ZoneId.of("America/New_York"));

    assertThat(new JapanClock(newYork).now()).hasToString("2027-01-01T00:00+09:00");
  }
}
