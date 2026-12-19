package com.bouquet.testing;

import com.bouquet.shared.JapanClock;
import java.time.Instant;
import java.time.InstantSource;
import java.time.OffsetDateTime;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** テスト用の時計です。決まった日時を返し、好きな日時に替えられます。 */
@TestConfiguration(proxyBeanMethods = false)
public class TestClock implements InstantSource {

  /** 見本の画面と同じ「今日」（2026 年 12 月 21 日）の朝です。 */
  public static final OffsetDateTime DEFAULT_NOW =
      OffsetDateTime.parse("2026-12-21T10:00:00+09:00");

  private volatile Instant now = DEFAULT_NOW.toInstant();

  public void set(OffsetDateTime dateTime) {
    now = dateTime.toInstant();
  }

  @Override
  public Instant instant() {
    return now;
  }

  @Bean
  @Primary
  JapanClock fixedJapanClock() {
    return new JapanClock(this);
  }
}
