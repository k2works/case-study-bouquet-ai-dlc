package com.bouquet;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.catalog.screen.CatalogScreen;
import com.bouquet.ordering.screen.OrderEntry;
import com.bouquet.ordering.screen.OrderingScreen;
import com.bouquet.ordering.screen.PhoneOrderEntry;
import com.bouquet.ordering.screen.PlacedOrder;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.TestAccounts;
import com.bouquet.testing.TestShop;
import java.util.Arrays;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 電話注文の操作の速さを測ります（NFR1.40、NFR1.42、NFR1.43）。
 *
 * <p>受注 9,000 件と、販売中の花束 100 件がある状態で、30 回温めた後に 100 回測り、小さい順で 95 番目が 1 秒以内であることを確かめます。 ふだんのテストと CI
 * では動かしません。
 */
@Tag("u8")
@Tag("speed")
class PhoneOrderSpeedTest extends DatabaseTest {

  private static final int WARM_UP = 30;
  private static final int MEASURED = 100;
  private static final double LIMIT_MS = 1000;
  private static final int ORDERS = 9_000;
  private static final int BOUQUETS = 100;

  @Autowired private OrderingScreen ordering;
  @Autowired private CatalogScreen catalog;
  @Autowired private TestAccounts accounts;
  @Autowired private TestShop shop;

  private final SoftAssertions softly = new SoftAssertions();
  private SessionToken clerk;
  private long bouquetId;

  @BeforeEach
  void データを入れる() {
    accounts.customer("例 背景", "background@example.com");
    shop.orders(ORDERS);
    for (int i = 0; i < BOUQUETS; i++) {
      bouquetId = shop.bouquet("花束 " + i, 5000);
    }
    clerk = accounts.loggedInStaff(Role.ORDER_CLERK);
  }

  private PhoneOrderEntry entry(String deliveryDate) {
    return new PhoneOrderEntry(
        "例 電話子",
        "000-0000-0101",
        new OrderEntry(
            String.valueOf(bouquetId),
            deliveryDate,
            "例 花子",
            "東京都例区例町 1-2-3",
            "000-0000-0002",
            "ひみつのお祝い"));
  }

  private String newKey() {
    return ((Result.Ok<com.bouquet.ordering.screen.SubmissionKey>)
            ordering.issuePhoneSubmissionKey(clerk))
        .value()
        .value();
  }

  @Test
  void 画面を開く() {
    report(
        "S-12 を開く",
        measure(() -> {
          Result<?> key = ordering.issuePhoneSubmissionKey(clerk);
          Result<?> bouquets = catalog.onSaleBouquets();
          assertThat(key).isInstanceOf(Result.Ok.class);
          assertThat(bouquets).isInstanceOf(Result.Ok.class);
        }));
    softly.assertAll();
  }

  @Test
  void 登録と再送() {
    String[] keys = new String[WARM_UP + MEASURED];
    for (int i = 0; i < keys.length; i++) {
      keys[i] = newKey();
    }
    int[] next = {0};
    String[] used = new String[keys.length];
    report(
        "登録",
        measure(() -> {
          String key = keys[next[0]];
          used[next[0]++] = key;
          Result<PlacedOrder> result = ordering.placePhoneOrder(clerk, key, entry("2026-12-25"));
          assertThat(result).isInstanceOf(Result.Ok.class);
          assertThat(((Result.Ok<PlacedOrder>) result).value().created()).isTrue();
        }));
    next[0] = 0;
    report(
        "再送",
        measure(() -> {
          Result<PlacedOrder> result =
              ordering.placePhoneOrder(clerk, used[next[0]++], entry("2026-12-25"));
          assertThat(result).isInstanceOf(Result.Ok.class);
          assertThat(((Result.Ok<PlacedOrder>) result).value().created()).isFalse();
        }));
    softly.assertAll();
  }

  @Test
  void 範囲の外と販売停止の断り() {
    report(
        "範囲の外の断り",
        measure(() ->
            assertThat(ordering.placePhoneOrder(clerk, newKey(), entry("2026-12-23")))
                .isInstanceOf(Result.Refused.class)));
    jdbc.update(
        "update catalog.bouquet set sale_status = 'STOPPED' where bouquet_id = ?", bouquetId);
    report(
        "販売停止の断り",
        measure(() -> {
          Result<PlacedOrder> result =
              ordering.placePhoneOrder(clerk, newKey(), entry("2026-12-25"));
          assertThat(result.refusedFor(RefusalReason.BOUQUET_STOPPED)).isTrue();
        }));
    softly.assertAll();
  }

  private double[] measure(Runnable operation) {
    double[] times = new double[MEASURED];
    for (int i = -WARM_UP; i < MEASURED; i++) {
      long start = System.nanoTime();
      operation.run();
      double time = (System.nanoTime() - start) / 1_000_000.0;
      if (i >= 0) {
        times[i] = time;
      }
    }
    return times;
  }

  private void report(String name, double[] times) {
    double[] sorted = times.clone();
    Arrays.sort(sorted);
    double p95 = sorted[MEASURED * 95 / 100 - 1];
    System.out.printf(
        "速さ | 電話注文 %s | 中央 %.0f ms | 95 番目 %.0f ms | 最大 %.0f ms%n",
        name, sorted[MEASURED / 2 - 1], p95, sorted[MEASURED - 1]);
    softly.assertThat(p95).as(name + " の 95 番目の時間（ミリ秒）").isLessThanOrEqualTo(LIMIT_MS);
  }
}
