package bouquet.ordering.calculation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.util.TimeZone;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u8")
@DisplayName("個人情報の期限の日（BR45.1、AC9.2.1、AC9.2.6）")
class RetentionCutoffTest {
  private static final LocalDate SHIPPED_ON = LocalDate.of(2026, 4, 10);

  private static boolean expired(
      LocalDate today, String status, LocalDate shipped, LocalDate delivery) {
    return RetentionCutoff.isExpired(today, status, shipped, delivery);
  }

  @Test
  @DisplayName("出荷済みは出荷した日から数える。ちょうど 1 年の日はまだ読め、翌日の処理から対象")
  void shippedCountsFromShippedOn() {
    var delivery = LocalDate.of(2026, 4, 11);

    assertThat(expired(LocalDate.of(2027, 4, 10), "shipped", SHIPPED_ON, delivery)).isFalse();
    assertThat(expired(LocalDate.of(2027, 4, 11), "shipped", SHIPPED_ON, delivery)).isTrue();
    assertThat(expired(LocalDate.of(2026, 4, 11), "shipped", SHIPPED_ON, delivery)).isFalse();
  }

  @Test
  @DisplayName("取り消しと出荷できずは届け日から数える（出荷できずにした日ではない）")
  void cancelledAndCouldNotShipCountFromDelivery() {
    var delivery = LocalDate.of(2026, 4, 12);

    for (var status : new String[] {"cancelled", "could-not-ship"}) {
      assertThat(expired(LocalDate.of(2027, 4, 12), status, null, delivery)).isFalse();
      assertThat(expired(LocalDate.of(2027, 4, 13), status, null, delivery)).isTrue();
    }
    var period = RetentionCutoff.periodOf("could-not-ship", SHIPPED_ON, delivery);
    assertThat(period.countFrom()).isEqualTo(delivery);
  }

  @Test
  @DisplayName("出荷前（受付済み、結束済み）も届け日から 1 年と 1 日で対象")
  void beforeShippingCountsFromDelivery() {
    var delivery = LocalDate.of(2026, 4, 12);

    for (var status : new String[] {"accepted", "bundled"}) {
      assertThat(expired(LocalDate.of(2027, 4, 12), status, null, delivery)).isFalse();
      assertThat(expired(LocalDate.of(2027, 4, 13), status, null, delivery)).isTrue();
    }
  }

  @Test
  @DisplayName("2 月 29 日の出荷は、翌年の 2 月 28 日が期限の日。3 月 1 日の処理から対象")
  void leapDayShipment() {
    var shipped = LocalDate.of(2028, 2, 29);

    var period = RetentionCutoff.periodOf("shipped", shipped, LocalDate.of(2028, 3, 1));

    assertThat(period.lastReadable()).isEqualTo(LocalDate.of(2029, 2, 28));
    assertThat(period.isExpiredOn(LocalDate.of(2029, 2, 28))).isFalse();
    assertThat(period.isExpiredOn(LocalDate.of(2029, 3, 1))).isTrue();
  }

  @Test
  @DisplayName("出荷済みで出荷日がなければ、受け付けない")
  void shippedNeedsShippedOn() {
    assertThatThrownBy(() -> RetentionCutoff.periodOf("shipped", null, LocalDate.of(2026, 4, 11)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> RetentionCutoff.periodOf("unknown", null, LocalDate.of(2026, 4, 11)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("日本時間の 0 時をまたぐ。UTC の 14:59:59 は同じ日、15:00:00 は翌日")
  void japanMidnight() {
    assertThat(RetentionCutoff.japanToday(Instant.parse("2027-04-10T14:59:59Z")))
        .isEqualTo(LocalDate.of(2027, 4, 10));
    assertThat(RetentionCutoff.japanToday(Instant.parse("2027-04-10T15:00:00Z")))
        .isEqualTo(LocalDate.of(2027, 4, 11));
  }

  @Test
  @DisplayName("入れ物の時刻帯が UTC でも日本時間でも、結果が同じ")
  void sameInUtcAndTokyo() {
    var original = TimeZone.getDefault();
    try {
      var instant = Instant.parse("2027-04-10T15:00:00Z");
      TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
      var utc = RetentionCutoff.japanToday(instant);
      var utcExpired = expired(utc, "shipped", SHIPPED_ON, SHIPPED_ON.plusDays(1));
      TimeZone.setDefault(TimeZone.getTimeZone("Asia/Tokyo"));
      var tokyo = RetentionCutoff.japanToday(instant);
      var tokyoExpired = expired(tokyo, "shipped", SHIPPED_ON, SHIPPED_ON.plusDays(1));

      assertThat(utc).isEqualTo(tokyo).isEqualTo(LocalDate.of(2027, 4, 11));
      assertThat(utcExpired).isTrue().isEqualTo(tokyoExpired);
    } finally {
      TimeZone.setDefault(original);
    }
  }

  @Test
  @DisplayName("選び出しの境目の日は、1 件ごとの判定と、どの日でも同じ答え（うるう日をまたぐ範囲を含む）")
  void latestExpiredCountDateMatchesPerOrderRule() {
    var start = LocalDate.of(2027, 12, 1);
    for (var day = start; day.isBefore(LocalDate.of(2029, 12, 31)); day = day.plusDays(1)) {
      var limit = RetentionCutoff.latestExpiredCountDate(day);
      assertThat(RetentionCutoff.periodOf("shipped", limit, limit).isExpiredOn(day))
          .as("境目の日 %s（今日 %s）は対象", limit, day)
          .isTrue();
      var next = limit.plusDays(1);
      assertThat(RetentionCutoff.periodOf("shipped", next, next).isExpiredOn(day))
          .as("境目の翌日 %s（今日 %s）は対象でない", next, day)
          .isFalse();
    }
  }
}
