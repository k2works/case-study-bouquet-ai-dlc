package com.bouquet.ordering;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.ordering.screen.OrderDetail;
import com.bouquet.ordering.screen.OrderEntry;
import com.bouquet.ordering.screen.OrderNumber;
import com.bouquet.ordering.screen.OrderStatus;
import com.bouquet.ordering.screen.OrderingScreen;
import com.bouquet.ordering.screen.OwnOrder;
import com.bouquet.ordering.screen.PlacedOrder;
import com.bouquet.shared.DeliveryWindow;
import com.bouquet.shared.FieldError;
import com.bouquet.shared.FieldReason;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import com.bouquet.testing.Concurrently;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.TestAccounts;
import com.bouquet.testing.TestClock;
import com.bouquet.testing.TestShop;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 注文の確定と取り消しの決まりを、本物の商品と会員で確かめます（BR17〜BR23）。
 *
 * <p>今日は 2026 年 12 月 21 日、花束の単品のリードタイムは 2 日なので、選べる届け日は 12 月 24 日から 3 月 21 日までです。
 */
@Tag("u4")
class OrderRulesTest extends DatabaseTest {

  private static final LocalDate EARLIEST = LocalDate.of(2026, 12, 24);
  private static final LocalDate LATEST = LocalDate.of(2027, 3, 21);

  @Autowired private OrderingScreen ordering;
  @Autowired private TestAccounts accounts;
  @Autowired private TestShop shop;

  private SessionToken taro;
  private SessionToken jiro;
  private SessionToken clerk;
  private long bouquetId;

  @BeforeEach
  void 得意先と受注スタッフがログインし_花束を用意する() {
    taro = accounts.loggedInCustomer("例 太郎", "taro@example.com");
    jiro = accounts.loggedInCustomer("例 次郎", "jiro@example.com");
    clerk = accounts.loggedInStaff(Role.ORDER_CLERK);
    bouquetId = shop.bouquet("春の花束", 5000);
  }

  @Test
  void 選べる範囲は_最短が花材のそろう日の翌日で_最長が今日から_90_日後() {
    assertThat(ordering.deliveryWindow(taro, bouquetId))
        .isEqualTo(Result.ok(new DeliveryWindow(EARLIEST, LATEST)));
  }

  @Test
  void 範囲の両端の日は注文でき_その前後の日は断る() {
    assertThat(placed(taro, EARLIEST)).isInstanceOf(Result.Ok.class);
    assertThat(placed(taro, LATEST)).isInstanceOf(Result.Ok.class);

    assertThat(placed(taro, EARLIEST.minusDays(1)))
        .isEqualTo(Result.invalid(List.of(tooEarly("2026-12-24"))));
    assertThat(placed(taro, LATEST.plusDays(1)))
        .isEqualTo(Result.invalid(List.of(tooLate("2027-03-21"))));
    assertThat(countOf("ordering.customer_order")).isEqualTo(2);
  }

  @Test
  void 入力の誤りと範囲の誤りを_1_度にすべて返す() {
    OrderEntry entry = entry(EARLIEST.minusDays(1), "", "花".repeat(201));

    assertThat(ordering.checkInput(taro, entry))
        .isEqualTo(
            Result.invalid(
                List.of(
                    tooEarly("2026-12-24"),
                    new FieldError("recipientName", FieldReason.EMPTY),
                    new FieldError("message", null, FieldReason.TOO_LONG, "201"))));
  }

  @Test
  @Tag("u8")
  void 範囲が空の花束は_どの日も届け日を選べないとして断り_受注を作らない() {
    jdbc.update("update catalog.item set lead_time_days = 90");

    assertThat(ordering.deliveryWindow(taro, bouquetId))
        .isEqualTo(Result.ok(new DeliveryWindow(LocalDate.of(2027, 3, 22), LATEST)));
    assertThat(ordering.checkInput(taro, entry(EARLIEST, "例 花子", null)))
        .isEqualTo(Result.invalid(List.of(noWindow())));
    assertThat(placed(taro, LATEST)).isEqualTo(Result.invalid(List.of(noWindow())));
    assertThat(countOf("ordering.customer_order")).isZero();
  }

  @Test
  void 販売停止の花束は_範囲を読めず_確定も断る() {
    jdbc.update("update catalog.bouquet set sale_status = 'STOPPED'");

    assertThat(ordering.deliveryWindow(taro, bouquetId))
        .isEqualTo(Result.refused(RefusalReason.NOT_FOUND));
    assertThat(placed(taro, EARLIEST)).isEqualTo(Result.refused(RefusalReason.BOUQUET_STOPPED));
    assertThat(ordering.deliveryWindow(taro, 999))
        .isEqualTo(Result.refused(RefusalReason.NOT_FOUND));
  }

  @Test
  void 同じ番号の再送は_最初の注文番号を返し_受注を増やさない() {
    String key = keyFor(taro);

    PlacedOrder first = value(ordering.placeWebOrder(taro, key, entry(EARLIEST)));
    PlacedOrder second = value(ordering.placeWebOrder(taro, key, entry(EARLIEST)));

    assertThat(first.created()).isTrue();
    assertThat(second).isEqualTo(new PlacedOrder(first.orderNumber(), false));
    assertThat(countOf("ordering.customer_order")).isEqualTo(1);
  }

  @Test
  void 再送は_内容を見ず_24_時間を過ぎても_取り消されていても同じ結果になる() {
    String key = keyFor(taro);
    PlacedOrder first = value(ordering.placeWebOrder(taro, key, entry(EARLIEST)));
    value(ordering.cancelOrder(clerk, first.orderNumber()));
    travelTo(TestClock.DEFAULT_NOW.plusHours(26));

    assertThat(ordering.placeWebOrder(taro, key, entry(LATEST.plusDays(30))))
        .isEqualTo(Result.ok(new PlacedOrder(first.orderNumber(), false)));
  }

  @Test
  void ほかの得意先の番号での再送は_発行していない番号と同じに断る() {
    String key = keyFor(taro);
    value(ordering.placeWebOrder(taro, key, entry(EARLIEST)));

    assertThat(ordering.placeWebOrder(jiro, key, entry(EARLIEST)))
        .isEqualTo(Result.invalid(List.of(new FieldError("submissionKey", FieldReason.FORMAT))));
  }

  @Test
  void 番号は_24_時間ちょうどまで使え_それを過ぎると断る() {
    String limit = keyFor(taro);
    travelTo(TestClock.DEFAULT_NOW.plusHours(24));
    assertThat(ordering.placeWebOrder(taro, limit, entry(LATEST))).isInstanceOf(Result.Ok.class);

    travelTo(TestClock.DEFAULT_NOW);
    String late = keyFor(taro);
    travelTo(TestClock.DEFAULT_NOW.plusHours(24).plusSeconds(1));
    assertThat(ordering.placeWebOrder(taro, late, entry(LATEST)))
        .isEqualTo(Result.invalid(List.of(new FieldError("submissionKey", FieldReason.FORMAT))));
  }

  @Test
  void 断られた確定は番号を使い切らず_直して同じ番号でもう一度確定できる() {
    String key = keyFor(taro);

    assertThat(ordering.placeWebOrder(taro, key, entry(EARLIEST.minusDays(1))))
        .isInstanceOf(Result.Refused.class);
    assertThat(ordering.placeWebOrder(taro, key, entry(EARLIEST)))
        .isEqualTo(Result.ok(new PlacedOrder(new OrderNumber(1), true)));
  }

  @Test
  void 番号を発行すると_24_時間を過ぎた記録だけが消える() {
    String old = keyFor(taro);
    travelTo(TestClock.DEFAULT_NOW.plusHours(25));

    keyFor(taro);

    assertThat(countOf("ordering.order_submission")).isEqualTo(1);
    assertThat(
            jdbc.queryForObject(
                "select count(*) from ordering.order_submission where submission_key = ?",
                Integer.class,
                old))
        .isZero();
  }

  @Test
  void 取り消すと_状態と_3_項目が書かれ_注文したときの内容は変わらない() {
    PlacedOrder placed = value(ordering.placeWebOrder(taro, keyFor(taro), entry(EARLIEST)));
    String before = copiedContents();

    OrderDetail cancelled = value(ordering.cancelOrder(clerk, placed.orderNumber()));

    assertThat(cancelled.status()).isEqualTo(OrderStatus.CANCELLED);
    assertThat(cancelled.cancelledByName()).isEqualTo("例 花子");
    assertThat(cancelled.cancelledAt()).isNotNull();
    assertThat(cancelled.cancellable()).isFalse();
    assertThat(copiedContents()).isEqualTo(before);
  }

  @Test
  void 取り消しの断りは_すでに取消が先で_次に出荷日以降_ない番号の順に決まる() {
    PlacedOrder soon = value(ordering.placeWebOrder(taro, keyFor(taro), entry(EARLIEST)));
    PlacedOrder later = value(ordering.placeWebOrder(taro, keyFor(taro), entry(LATEST)));

    // 出荷日の前日の終わり（12 月 22 日の 23 時 59 分）までは取り消せ、出荷日の 0 時からは取り消せない
    travelTo(OffsetDateTime.parse("2026-12-23T00:00:00+09:00"));
    assertThat(ordering.cancelOrder(clerk, soon.orderNumber()))
        .isEqualTo(Result.refused(RefusalReason.CANCEL_TOO_LATE));
    assertThat(ordering.orderDetail(clerk, soon.orderNumber()))
        .matches(result -> value(result).cancelRefusal() == RefusalReason.CANCEL_TOO_LATE);

    travelTo(OffsetDateTime.parse("2026-12-22T23:59:59+09:00"));
    assertThat(ordering.cancelOrder(clerk, soon.orderNumber())).isInstanceOf(Result.Ok.class);
    assertThat(ordering.cancelOrder(clerk, soon.orderNumber()))
        .isEqualTo(Result.refused(RefusalReason.ALREADY_UPDATED));

    // 取消にした後で出荷日を過ぎても、先に見るのは「すでに取消」
    travelTo(OffsetDateTime.parse("2026-12-30T00:00:00+09:00"));
    assertThat(ordering.cancelOrder(clerk, soon.orderNumber()))
        .isEqualTo(Result.refused(RefusalReason.ALREADY_UPDATED));
    assertThat(ordering.cancelOrder(clerk, new OrderNumber(999)))
        .isEqualTo(Result.refused(RefusalReason.NOT_FOUND));
    assertThat(ordering.cancelOrder(clerk, later.orderNumber())).isInstanceOf(Result.Ok.class);
  }

  @Test
  void 得意先は取り消せず_受注スタッフだけが取り消せる() {
    PlacedOrder placed = value(ordering.placeWebOrder(taro, keyFor(taro), entry(EARLIEST)));
    SessionToken florist = accounts.loggedInStaff(Role.FLORIST);

    assertThat(ordering.cancelOrder(taro, placed.orderNumber()))
        .isEqualTo(Result.refused(RefusalReason.STAFF_ONLY));
    assertThat(ordering.cancelOrder(florist, placed.orderNumber()))
        .isEqualTo(Result.refused(RefusalReason.ROLE_MISSING));
    assertThat(ordering.orderDetail(taro, placed.orderNumber()))
        .isEqualTo(Result.refused(RefusalReason.STAFF_ONLY));
  }

  @Test
  void 同時に取り消しても_成功は_1_回だけで_残りは先に取り消されたと断られる() throws Exception {
    PlacedOrder placed = value(ordering.placeWebOrder(taro, keyFor(taro), entry(EARLIEST)));

    List<Result<OrderDetail>> results =
        Concurrently.run(6, () -> ordering.cancelOrder(clerk, placed.orderNumber()));

    assertThat(results).filteredOn(result -> result instanceof Result.Ok<OrderDetail>).hasSize(1);
    assertThat(results)
        .filteredOn(result -> !(result instanceof Result.Ok<OrderDetail>))
        .containsOnly(Result.refused(RefusalReason.ALREADY_UPDATED));
  }

  @Test
  void 取り消した注文を得意先が読むと_取り消されたことと日が分かり_スタッフの情報は出ない() {
    PlacedOrder placed = value(ordering.placeWebOrder(taro, keyFor(taro), entry(EARLIEST)));
    value(ordering.cancelOrder(clerk, placed.orderNumber()));

    OwnOrder own = value(ordering.ownOrder(taro, placed.orderNumber()));

    assertThat(own.status()).isEqualTo(OrderStatus.CANCELLED);
    assertThat(own.cancelledOn()).isEqualTo(LocalDate.of(2026, 12, 21));
    assertThat(own.toString()).doesNotContain("例 花子");
    assertThat(ordering.ownOrder(jiro, placed.orderNumber()))
        .isEqualTo(Result.refused(RefusalReason.NOT_FOUND));
  }

  @Test
  void 商品を直しても_受け付けた受注の内容と価格と日付は変わらない() {
    PlacedOrder placed = value(ordering.placeWebOrder(taro, keyFor(taro), entry(EARLIEST)));

    jdbc.update("update catalog.bouquet set name = '夏の花束', price = 9000");
    jdbc.update("update catalog.item set name = '白バラ', lead_time_days = 30");

    OrderDetail detail = value(ordering.orderDetail(clerk, placed.orderNumber()));
    assertThat(detail.bouquetName()).isEqualTo("春の花束");
    assertThat(detail.price()).isEqualTo(5000);
    assertThat(detail.composition())
        .extracting(OrderDetail.Line::itemName)
        .containsExactly("春の花束の花材");
    assertThat(detail.deliveryDate()).isEqualTo(EARLIEST);
    assertThat(detail.shippingDate()).isEqualTo(EARLIEST.minusDays(1));
  }

  /** 時計を進め、ログインの期限が切れないように、最後の操作の日時も進めます。 */
  private void travelTo(OffsetDateTime moment) {
    testClock.set(moment);
    jdbc.update("update accounts.login_session set last_activity_at = ?", moment);
  }

  private String copiedContents() {
    return String.join(
        "|",
        jdbc.queryForList(
            "select (to_jsonb(t) - 'status' - 'cancelled_at' - 'cancelled_by_staff_id'"
                + " - 'cancelled_by_name')::text from ordering.customer_order t",
            String.class));
  }

  private Result<PlacedOrder> placed(SessionToken token, LocalDate deliveryDate) {
    return ordering.placeWebOrder(token, keyFor(token), entry(deliveryDate));
  }

  private String keyFor(SessionToken token) {
    return value(ordering.issueSubmissionKey(token)).value();
  }

  private OrderEntry entry(LocalDate deliveryDate) {
    return entry(deliveryDate, "例 花子", null);
  }

  private OrderEntry entry(LocalDate deliveryDate, String name, String message) {
    return new OrderEntry(
        String.valueOf(bouquetId),
        deliveryDate.toString(),
        name,
        "東京都例区例町 1-2-3",
        "000-0000-0002",
        message);
  }

  private static FieldError tooEarly(String earliest) {
    return new FieldError("deliveryDate", null, FieldReason.TOO_EARLY, earliest);
  }

  private static FieldError noWindow() {
    return new FieldError("deliveryDate", null, FieldReason.NO_WINDOW, null);
  }

  private static FieldError tooLate(String latest) {
    return new FieldError("deliveryDate", null, FieldReason.TOO_LATE, latest);
  }

  private static <T> T value(Result<T> result) {
    assertThat(result).isInstanceOf(Result.Ok.class);
    return ((Result.Ok<T>) result).value();
  }
}
