package com.bouquet.ordering;

import static com.bouquet.ordering.PhoneScenes.entry;
import static com.bouquet.ordering.PhoneScenes.value;
import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.ordering.screen.OrderingScreen;
import com.bouquet.ordering.screen.PhoneOrderEntry;
import com.bouquet.ordering.screen.PlacedOrder;
import com.bouquet.shared.Result;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import com.bouquet.testing.Concurrently;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.HeldChange;
import com.bouquet.testing.TestAccounts;
import com.bouquet.testing.TestClock;
import com.bouquet.testing.TestShop;
import java.util.List;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** 電話注文の同じ番号の 2 回目を確かめます（BR38.5、NFR8.66）。 */
@Tag("u8")
class PhoneReplayTest extends DatabaseTest {

  @Autowired private OrderingScreen ordering;
  @Autowired private TestAccounts accounts;
  @Autowired private TestShop shop;

  private SessionToken clerk;
  private long bouquetId;

  @BeforeEach
  void 受注スタッフがログインし_花束を用意する() {
    clerk = accounts.loggedInStaff(Role.ORDER_CLERK);
    bouquetId = shop.bouquet("春の花束", 5000);
  }

  private String phoneKey() {
    return value(ordering.issuePhoneSubmissionKey(clerk)).value();
  }

  @Test
  void 続けて送ると_受注は_1_件だけで_再送は最初の注文番号と_新しく作っていない_を返す() {
    String key = phoneKey();

    PlacedOrder first = value(ordering.placePhoneOrder(clerk, key, entry(bouquetId, "2026-12-25")));
    PlacedOrder second =
        value(ordering.placePhoneOrder(clerk, key, entry(bouquetId, "2026-12-25")));
    PlacedOrder third = value(ordering.placePhoneOrder(clerk, key, entry(bouquetId, "2027-01-05")));

    assertThat(first.created()).isTrue();
    assertThat(second).isEqualTo(new PlacedOrder(first.orderNumber(), false));
    assertThat(third).isEqualTo(new PlacedOrder(first.orderNumber(), false));
    assertThat(countOf("ordering.customer_order")).isEqualTo(1);
    assertThat(
            jdbc.queryForObject(
                "select delivery_date::text from ordering.customer_order", String.class))
        .isEqualTo("2026-12-25");
  }

  @Test
  void 再送は入力を見ない_誤った入力でも_期限が切れても_取り消されていても_同じ結果になる() {
    String key = phoneKey();
    PlacedOrder first = value(ordering.placePhoneOrder(clerk, key, entry(bouquetId, "2026-12-25")));
    value(ordering.cancelOrder(clerk, first.orderNumber()));
    testClock.set(TestClock.DEFAULT_NOW.plusHours(26));
    jdbc.update(
        "update accounts.login_session set last_activity_at = ?",
        testClock.instant().atOffset(java.time.ZoneOffset.ofHours(9)));

    assertThat(
            ordering.placePhoneOrder(
                clerk, key, new PhoneOrderEntry("", "", entry(bouquetId, "x").order())))
        .isEqualTo(Result.ok(new PlacedOrder(first.orderNumber(), false)));
    assertThat(countOf("ordering.customer_order")).isEqualTo(1);
  }

  @Test
  void 同時に送っても_受注は_1_件だけで_作ったのは_1_回だけ() throws Exception {
    String key = phoneKey();

    List<Result<PlacedOrder>> results =
        Concurrently.run(
            8, () -> ordering.placePhoneOrder(clerk, key, entry(bouquetId, "2026-12-25")));

    assertThat(results).allMatch(result -> result instanceof Result.Ok<PlacedOrder>);
    assertThat(results.stream().map(result -> value(result).orderNumber()).distinct()).hasSize(1);
    assertThat(results.stream().filter(result -> value(result).created()).count()).isEqualTo(1);
    assertThat(countOf("ordering.customer_order")).isEqualTo(1);
  }

  @Test
  void 先の操作が保存を終える前に届いた_2_つ目は_待ってから最初の注文番号を返す() throws Exception {
    String key = phoneKey();
    String held =
        """
        insert into ordering.customer_order (
          order_number, channel, status, received_at, submission_key, customer_id, orderer_name,
          orderer_phone, bouquet_id, bouquet_name, price, delivery_date, shipping_date,
          recipient_name, recipient_address, recipient_phone, message)
        values (nextval('ordering.order_number_seq'), 'PHONE', 'ACCEPTED',
          '2026-12-21T10:00:00+09:00', '%s', null, '例 電話子', '000', 1, '春の花束', 5000,
          date '2026-12-25', date '2026-12-24', '例 花子', '例町', '000', null)
        """
            .formatted(key);
    try (var holding = new HeldChange(jdbc, held);
        var executor = Executors.newSingleThreadExecutor()) {
      var second =
          executor.submit(
              () -> ordering.placePhoneOrder(clerk, key, entry(bouquetId, "2026-12-25")));

      holding.awaitWaiting(1);
      holding.commit();

      assertThat(second.get()).isEqualTo(Result.ok(new PlacedOrder(onlyOrderNumber(), false)));
    }
    assertThat(countOf("ordering.customer_order")).isEqualTo(1);
  }

  private com.bouquet.ordering.screen.OrderNumber onlyOrderNumber() {
    return new com.bouquet.ordering.screen.OrderNumber(
        jdbc.queryForObject("select order_number from ordering.customer_order", Long.class));
  }
}
