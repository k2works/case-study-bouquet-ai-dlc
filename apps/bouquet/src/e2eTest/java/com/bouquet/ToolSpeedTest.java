package com.bouquet;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.accounts.parts.AccountRecovery;
import com.bouquet.accounts.parts.NewStaff;
import com.bouquet.accounts.parts.StaffAdministration;
import com.bouquet.ordering.parts.ErasedCustomer;
import com.bouquet.ordering.parts.PersonalDataErasure;
import com.bouquet.shared.OperatorKind;
import com.bouquet.shared.Result;
import com.bouquet.shared.Role;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.ErasureScenes;
import com.bouquet.testing.TestAccounts;
import com.bouquet.testing.TestShop;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 手順書の道具の操作の速さを測ります（NFR1.37、NFR1.39、performance-design.md）。
 *
 * <p>画面を使わず、{@code parts} の入口を、データベースつきで直接呼びます。受注 9,000 件がある状態で、30 回温めた後に 100 回測り、小さい順で 95 番目が 3
 * 秒以内であることを確かめます。 ふだんのテストと CI では動かしません。
 */
@Tag("u7")
@Tag("speed")
class ToolSpeedTest extends DatabaseTest {

  private static final int WARM_UP = 30;
  private static final int MEASURED = 100;
  private static final double LIMIT_MS = 3000;
  private static final int ORDERS = 9_000;
  private static final int CUSTOMER_ORDERS = 100;
  private static final int LARGE_CUSTOMER_ORDERS = 1_000;
  private static final String PASSWORD = "reiyou-no-aikotoba-1";

  @Autowired private PersonalDataErasure erasure;
  @Autowired private StaffAdministration staff;
  @Autowired private AccountRecovery recovery;
  @Autowired private TestAccounts accounts;
  @Autowired private TestShop shop;

  private final SoftAssertions softly = new SoftAssertions();
  private ErasureScenes scenes;
  private int serial;

  @BeforeEach
  void データを入れる() {
    scenes = new ErasureScenes(jdbc);
    // 受注 9,000 件は、この背景の会員（1 番）の受注です。測る会員は 2 番以降になります
    accounts.customer("例 背景", "background@example.com");
    shop.orders(ORDERS);
  }

  @Test
  void 受注_100_件の会員の消去と_消去の確かめ() {
    double[] erased = new double[MEASURED];
    double[] checked = new double[MEASURED];
    for (int i = -WARM_UP; i < MEASURED; i++) {
      String email = "customer-" + ++serial + "@example.com";
      accounts.customer("例 太郎", email);
      long customerId =
          jdbc.queryForObject(
              "select customer_id from accounts.customer where email = ?", Long.class, email);
      scenes.pastOrders(customerId, CUSTOMER_ORDERS);

      long start = System.nanoTime();
      Result<ErasedCustomer> result = erasure.eraseCustomer(email);
      double eraseTime = (System.nanoTime() - start) / 1_000_000.0;
      assertThat(result).isInstanceOf(Result.Ok.class);

      List<Long> numbers = ((Result.Ok<ErasedCustomer>) result).value().orderNumbers();
      start = System.nanoTime();
      Result<List<String>> remaining = erasure.remaining(numbers, customerId, null);
      double checkTime = (System.nanoTime() - start) / 1_000_000.0;
      assertThat(remaining).isEqualTo(Result.ok(List.of()));

      if (i >= 0) {
        erased[i] = eraseTime;
        checked[i] = checkTime;
      }
    }
    report("会員の消去（受注 100 件）", erased);
    report("消去の確かめ（受注 100 件）", checked);
    softly.assertAll();
  }

  @Test
  void スタッフの追加() {
    double[] times =
        measure(() ->
            staff.add(
                new NewStaff(
                    "例 花子",
                    "staff-" + ++serial + "@example.com",
                    Set.of(Role.FLORIST),
                    PASSWORD.toCharArray())));
    report("スタッフの追加", times);
    softly.assertAll();
  }

  @Test
  void パスワードの再設定() {
    accounts.customer("例 太郎", "taro@example.com");
    double[] times =
        measure(() ->
            recovery.resetPassword(
                OperatorKind.CUSTOMER, "taro@example.com", PASSWORD.toCharArray()));
    report("パスワードの再設定", times);
    softly.assertAll();
  }

  @Test
  void 受注_1000_件の会員の消去を_1_回動かし_消し残しがない() {
    accounts.customer("例 太郎", "large@example.com");
    long customerId =
        jdbc.queryForObject(
            "select customer_id from accounts.customer where email = ?",
            Long.class,
            "large@example.com");
    scenes.pastOrders(customerId, LARGE_CUSTOMER_ORDERS);

    long start = System.nanoTime();
    Result<ErasedCustomer> result = erasure.eraseCustomer("large@example.com");
    double millis = (System.nanoTime() - start) / 1_000_000.0;

    System.out.printf("速さ | 会員の消去（受注 1,000 件、1 回） | %.0f ms%n", millis);
    List<Long> numbers = ((Result.Ok<ErasedCustomer>) result).value().orderNumbers();
    assertThat(numbers).hasSize(LARGE_CUSTOMER_ORDERS);
    assertThat(erasure.remaining(numbers, customerId, null)).isEqualTo(Result.ok(List.of()));
    assertThat(
            jdbc.queryForObject(
                "select count(*) from ordering.customer_order where customer_id = ?"
                    + " and recipient_name <> '消去済み'",
                Integer.class,
                customerId))
        .isZero();
  }

  private double[] measure(Supplier<Result<Long>> operation) {
    double[] times = new double[MEASURED];
    for (int i = -WARM_UP; i < MEASURED; i++) {
      long start = System.nanoTime();
      Result<Long> result = operation.get();
      double time = (System.nanoTime() - start) / 1_000_000.0;
      assertThat(result).isInstanceOf(Result.Ok.class);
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
        "速さ | %s | 中央 %.0f ms | 95 番目 %.0f ms | 最大 %.0f ms%n",
        name, sorted[MEASURED / 2 - 1], p95, sorted[MEASURED - 1]);
    softly.assertThat(p95).as(name + " の 95 番目の時間（ミリ秒）").isLessThanOrEqualTo(LIMIT_MS);
  }
}
