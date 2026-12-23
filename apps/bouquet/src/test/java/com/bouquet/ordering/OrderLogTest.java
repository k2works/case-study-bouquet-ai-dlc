package com.bouquet.ordering;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.ordering.screen.OrderEntry;
import com.bouquet.ordering.screen.OrderNumber;
import com.bouquet.ordering.screen.OrderingScreen;
import com.bouquet.ordering.screen.PlacedOrder;
import com.bouquet.ordering.screen.SubmissionKey;
import com.bouquet.shared.Result;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import com.bouquet.testing.BrokenInsert;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.TestAccounts;
import com.bouquet.testing.TestClock;
import com.bouquet.testing.TestShop;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** 受注と取り消しのログを確かめます（NFR10.13〜NFR10.17、NFR6.12）。 */
@Tag("u4")
@ExtendWith(OutputCaptureExtension.class)
class OrderLogTest extends DatabaseTest {

  @Autowired private OrderingScreen ordering;
  @Autowired private TestAccounts accounts;
  @Autowired private TestShop shop;

  private SessionToken taro;
  private SessionToken clerk;
  private long bouquetId;

  @BeforeEach
  void 得意先と受注スタッフがログインする() {
    taro = accounts.loggedInCustomer("例 太郎", "taro@example.com");
    clerk = accounts.loggedInStaff(Role.ORDER_CLERK);
    bouquetId = shop.bouquet("ひみつの春の花束", 5000);
  }

  @Test
  void 受注_再送_取り消し_番号の削除は_それぞれ_1_行だけ残り_個人情報は出ない(CapturedOutput output) {
    String old = key();
    OffsetDateTime later = TestClock.DEFAULT_NOW.plusHours(25);
    testClock.set(later);
    jdbc.update("update accounts.login_session set last_activity_at = ?", later);
    String key = key();
    OrderEntry entry = entry("2026-12-30");

    OrderNumber number =
        ((Result.Ok<PlacedOrder>) ordering.placeWebOrder(taro, key, entry)).value().orderNumber();
    ordering.placeWebOrder(taro, key, entry);
    ordering.cancelOrder(clerk, number);

    assertThat(changeLines(output))
        .containsExactly(
            "kind=change operation=ordering.submission.purged count=1",
            "kind=change operation=ordering.order.placed target=order:1 channel=WEB"
                + " operator=CUSTOMER:1",
            "kind=change operation=ordering.order.replayed target=order:1",
            "kind=change operation=ordering.order.cancelled target=order:1 staff=1");
    assertThat(output).doesNotContain("ひみつ", "例 花子", "000-0000-0002", "例 太郎", key, old, "東京都例区");
  }

  @Test
  void 断りと故障では_受注の行は残らない(CapturedOutput output) {
    ordering.placeWebOrder(taro, key(), entry("2026-12-22"));
    try (var _ = new BrokenInsert(jdbc, "ordering.customer_order_component", "true")) {
      assertThat(ordering.placeWebOrder(taro, key(), entry("2026-12-30")))
          .isInstanceOf(Result.Failed.class);
    }
    ordering.cancelOrder(clerk, new OrderNumber(999));

    assertThat(changeLines(output)).isEmpty();
    assertThat(output).containsOnlyOnce("kind=fault");
  }

  @Test
  void 範囲が空の花束の断りには_花束の番号だけの印が残る(CapturedOutput output) {
    jdbc.update("update catalog.item set lead_time_days = 90");

    ordering.checkInput(taro, entry("2026-12-30"));
    ordering.placeWebOrder(taro, key(), entry("2026-12-30"));

    assertThat(output.getAll().lines().filter(line -> line.contains("EMPTY_WINDOW")).toList())
        .hasSize(2)
        .allMatch(line ->
            line.contains("kind=notice type=EMPTY_WINDOW reason=TOO_EARLY bouquet=" + bouquetId));
    assertThat(output).doesNotContain("2026-12-30");
  }

  private String key() {
    return ((Result.Ok<SubmissionKey>) ordering.issueSubmissionKey(taro)).value().value();
  }

  private OrderEntry entry(String deliveryDate) {
    return new OrderEntry(
        String.valueOf(bouquetId),
        deliveryDate,
        "例 花子",
        "東京都例区例町 1-2-3",
        "000-0000-0002",
        "ひみつのメッセージ");
  }

  private static List<String> changeLines(CapturedOutput output) {
    return output
        .getAll()
        .lines()
        .filter(line -> line.contains("kind=change"))
        .map(line -> line.substring(line.indexOf("kind=change")))
        .toList();
  }
}
