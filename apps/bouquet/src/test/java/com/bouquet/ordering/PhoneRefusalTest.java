package com.bouquet.ordering;

import static com.bouquet.ordering.PhoneScenes.entry;
import static com.bouquet.ordering.PhoneScenes.order;
import static com.bouquet.ordering.PhoneScenes.value;
import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.ordering.screen.OrderingScreen;
import com.bouquet.ordering.screen.PhoneOrderEntry;
import com.bouquet.ordering.screen.PlacedOrder;
import com.bouquet.shared.FieldError;
import com.bouquet.shared.FieldReason;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.TestAccounts;
import com.bouquet.testing.TestClock;
import com.bouquet.testing.TestShop;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 電話注文の断りを確かめます（BR38.3、BR38.4、NFR8.67）。断りは何も保存せず、同じ番号でもう一度登録できます。
 *
 * <p>今日は 2026 年 12 月 21 日、選べる届け日は 12 月 24 日から 3 月 21 日までです。
 */
@Tag("u8")
class PhoneRefusalTest extends DatabaseTest {

  @Autowired private OrderingScreen ordering;
  @Autowired private TestAccounts accounts;
  @Autowired private TestShop shop;

  private SessionToken clerk;
  private SessionToken taro;
  private long bouquetId;

  @BeforeEach
  void 受注スタッフと得意先がログインし_花束を用意する() {
    clerk = accounts.loggedInStaff(Role.ORDER_CLERK);
    taro = accounts.loggedInCustomer("例 太郎", "taro@example.com");
    bouquetId = shop.bouquet("春の花束", 5000);
  }

  private String phoneKey() {
    return value(ordering.issuePhoneSubmissionKey(clerk)).value();
  }

  private Result<PlacedOrder> placePhone(String key, PhoneOrderEntry entry) {
    return ordering.placePhoneOrder(clerk, key, entry);
  }

  private void assertRefusedThenRetry(String key, PhoneOrderEntry bad, Result<?> expected) {
    assertThat(placePhone(key, bad)).isEqualTo(expected);
    assertThat(countOf("ordering.customer_order")).isZero();
    assertThat(countOf("ordering.customer_order_component")).isZero();
    assertThat(placePhone(key, entry(bouquetId, "2026-12-25"))).isInstanceOf(Result.Ok.class);
    assertThat(countOf("ordering.customer_order")).isEqualTo(1);
  }

  @Test
  void 受け付けた後に販売停止になった花束は_BOUQUET_STOPPED_で断り_元に戻せば同じ番号で登録できる() {
    String key = phoneKey();
    jdbc.update("update catalog.bouquet set sale_status = 'STOPPED'");

    assertThat(placePhone(key, entry(bouquetId, "2026-12-25")))
        .isEqualTo(Result.refused(RefusalReason.BOUQUET_STOPPED));
    assertThat(countOf("ordering.customer_order")).isZero();

    jdbc.update("update catalog.bouquet set sale_status = 'ON_SALE'");
    assertThat(placePhone(key, entry(bouquetId, "2026-12-25"))).isInstanceOf(Result.Ok.class);
  }

  @Test
  void ない花束は_NOT_FOUND_で断る() {
    assertRefusedThenRetry(
        phoneKey(),
        new PhoneOrderEntry("例 電話子", "000", order(bouquetId + 999, "2026-12-25")),
        Result.refused(RefusalReason.NOT_FOUND));
  }

  @Test
  void 届け日が範囲の外なら_最短か最長の日を添えて断る() {
    assertRefusedThenRetry(
        phoneKey(),
        entry(bouquetId, "2026-12-23"),
        Result.invalid(
            List.of(new FieldError("deliveryDate", null, FieldReason.TOO_EARLY, "2026-12-24"))));
    jdbc.update("truncate ordering.customer_order cascade");
    assertRefusedThenRetry(
        phoneKey(),
        entry(bouquetId, "2027-03-22"),
        Result.invalid(
            List.of(new FieldError("deliveryDate", null, FieldReason.TOO_LATE, "2027-03-21"))));
  }

  @Test
  void 範囲が空の花束は_どの日も_NO_WINDOW_で断り_日付の最短や最長は添えない() {
    jdbc.update("update catalog.item set lead_time_days = 90");

    assertThat(placePhone(phoneKey(), entry(bouquetId, "2026-12-25")))
        .isEqualTo(
            Result.invalid(
                List.of(new FieldError("deliveryDate", null, FieldReason.NO_WINDOW, null))));
    assertThat(placePhone(phoneKey(), entry(bouquetId, "2027-03-21")))
        .isEqualTo(
            Result.invalid(
                List.of(new FieldError("deliveryDate", null, FieldReason.NO_WINDOW, null))));
    assertThat(countOf("ordering.customer_order")).isZero();
  }

  @Test
  void 期限が切れた番号は_発行していない番号と同じに断り_新しく発行した番号なら登録できる() {
    String old = phoneKey();
    OffsetDateTime later = TestClock.DEFAULT_NOW.plusHours(25);
    testClock.set(later);
    jdbc.update("update accounts.login_session set last_activity_at = ?", later);

    assertThat(placePhone(old, entry(bouquetId, "2026-12-25")))
        .isEqualTo(Result.invalid(List.of(new FieldError("submissionKey", FieldReason.FORMAT))));
    assertThat(countOf("ordering.customer_order")).isZero();
    assertThat(placePhone(phoneKey(), entry(bouquetId, "2026-12-25")))
        .isInstanceOf(Result.Ok.class);
  }

  @Test
  void 確かめる順番は_WEB_の確定と同じで_最初に当てはまった断りで止まる() {
    jdbc.update("update catalog.bouquet set sale_status = 'STOPPED'");
    PhoneOrderEntry stoppedAndOutOfRange = entry(bouquetId, "2026-12-01");
    PhoneOrderEntry broken = new PhoneOrderEntry("", "", entry(bouquetId, "2026-12-01").order());
    String issued = phoneKey();

    // 入力の誤りが先
    assertThat(placePhone(issued, broken)).isInstanceOf(Result.Refused.class);
    assertThat(((Result.Refused<?>) placePhone(issued, broken)).reason())
        .isEqualTo(RefusalReason.INVALID_INPUT);
    assertThat(((Result.Refused<?>) placePhone(issued, broken)).errors())
        .extracting(FieldError::field)
        .containsExactly("orderer.name", "orderer.phone");
    // 次に番号
    assertThat(placePhone("発行していない番号", stoppedAndOutOfRange))
        .isEqualTo(Result.invalid(List.of(new FieldError("submissionKey", FieldReason.FORMAT))));
    // 次に販売停止。範囲の外よりも先
    assertThat(placePhone(issued, stoppedAndOutOfRange))
        .isEqualTo(Result.refused(RefusalReason.BOUQUET_STOPPED));
  }

  @Test
  void 同じ入力でも_WEB_と電話の確定は_同じ断りを返す() {
    long other = shop.bouquet("夏の花束", 4000);
    jdbc.update("update catalog.bouquet set sale_status = 'STOPPED' where bouquet_id = ?", other);
    List<String> dates = List.of("2026-12-01", "2026-12-24", "2027-03-21", "2027-03-22", "x");
    for (long id : new long[] {bouquetId, other, 999}) {
      for (String date : dates) {
        Result<PlacedOrder> web =
            ordering.placeWebOrder(
                taro, value(ordering.issueSubmissionKey(taro)).value(), order(id, date));
        Result<PlacedOrder> phone = placePhone(phoneKey(), entry(id, date));
        assertThat(kindOf(phone)).as("花束 %d 届け日 %s", id, date).isEqualTo(kindOf(web));
        jdbc.update("truncate ordering.customer_order cascade");
      }
    }
  }

  private static Object kindOf(Result<PlacedOrder> result) {
    return switch (result) {
      case Result.Ok<PlacedOrder> _ -> "ok";
      case Result.Refused<PlacedOrder> refused ->
          refused.reason() == RefusalReason.INVALID_INPUT
              ? refused.errors().stream()
                  .filter(error -> !error.field().startsWith("orderer."))
                  .toList()
              : refused.reason();
      case Result.Failed<PlacedOrder> _ -> "failed";
    };
  }

  @Test
  void 日付の境目では_今日が替わった日の範囲で確かめる() {
    jdbc.update("update catalog.item set lead_time_days = 2");
    String key = phoneKey();
    travelTo(OffsetDateTime.parse("2026-12-21T23:59:59+09:00"));
    // 今日が 12 月 21 日なら、最短は 12 月 24 日
    assertThat(placePhone(key, entry(bouquetId, "2026-12-24"))).isInstanceOf(Result.Ok.class);
    jdbc.update("truncate ordering.customer_order cascade");

    travelTo(OffsetDateTime.parse("2026-12-22T00:00:00+09:00"));
    // 日が替わると、最短は 12 月 25 日になる
    assertThat(placePhone(key, entry(bouquetId, "2026-12-24")))
        .isEqualTo(
            Result.invalid(
                List.of(
                    new FieldError("deliveryDate", null, FieldReason.TOO_EARLY, "2026-12-25"))));
    assertThat(placePhone(key, entry(bouquetId, "2026-12-25"))).isInstanceOf(Result.Ok.class);
  }

  private void travelTo(OffsetDateTime moment) {
    testClock.set(moment);
    jdbc.update("update accounts.login_session set last_activity_at = ?", moment);
  }
}
