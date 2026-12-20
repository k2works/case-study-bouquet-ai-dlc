package com.bouquet.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.catalog.screen.BouquetRegistration;
import com.bouquet.catalog.screen.CatalogScreen;
import com.bouquet.catalog.screen.ItemRegistration;
import com.bouquet.shared.FieldError;
import com.bouquet.shared.FieldReason;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import com.bouquet.testing.Concurrently;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.HeldChange;
import com.bouquet.testing.RunningShop;
import com.bouquet.testing.TestAccounts;
import com.bouquet.testing.TestClock;
import com.bouquet.testing.TestPostgres;
import com.bouquet.testing.TestShop;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** 同じ商品や同じ名前に、操作が同時に届いたときを確かめます（NFR8.16〜NFR8.18、NFR1.16）。 */
@Tag("u3")
@ExtendWith(OutputCaptureExtension.class)
class SimultaneousChangeTest extends DatabaseTest {

  private static final Result<?> ALREADY_UPDATED = Result.refused(RefusalReason.ALREADY_UPDATED);
  private static final Result<?> SAME_NAME =
      Result.invalid(List.of(new FieldError("name", FieldReason.DUPLICATE)));

  @Autowired private CatalogScreen catalog;
  @Autowired private TestAccounts testAccounts;
  @Autowired private TestShop shop;

  private final AtomicInteger number = new AtomicInteger();
  private SessionToken staff;

  @BeforeEach
  void すべての役割のスタッフがログインする() {
    staff = testAccounts.loggedInStaff(Role.values());
  }

  @Test
  void 同じ単品の修正が_10_件届いても_1_件だけが通る(CapturedOutput output) throws InterruptedException {
    String itemId = String.valueOf(shop.item("赤バラ"));

    List<Result<?>> results =
        Concurrently.run(
            10,
            () -> catalog.changeItem(staff, itemId, "1", item("単品 " + number.incrementAndGet())));

    assertOnlyOneOk(results, ALREADY_UPDATED);
    assertThat(jdbc.queryForObject("select revision from catalog.item", Integer.class))
        .isEqualTo(2);
    assertThat(output).doesNotContain("kind=fault");
  }

  @Test
  void 同じ花束の修正が_10_件届いても_1_件だけが通り_その値だけが残る(CapturedOutput output) throws InterruptedException {
    String bouquetId = String.valueOf(shop.bouquet("春の花束", 3000));
    long itemId = shop.item("赤バラ");

    List<Result<?>> results =
        Concurrently.run(
            10,
            () -> {
              String value = String.valueOf(number.incrementAndGet());
              return catalog.changeBouquet(
                  staff, bouquetId, "1", bouquet("花束 " + value, value, itemId, value));
            });

    assertOnlyOneOk(results, ALREADY_UPDATED);
    Result<?> saved =
        results.stream().filter(Result.Ok.class::isInstance).findFirst().orElseThrow();
    assertThat(catalog.bouquets(staff).map(List::getFirst)).isEqualTo(saved);
    assertThat(output).doesNotContain("kind=fault");
  }

  @Test
  void 同じ名前の登録が_10_件届いても_1_件だけが通り_断りだけをログに残す(CapturedOutput output) throws InterruptedException {
    long itemId = shop.item("ひまわり");

    assertOnlyOneOk(
        Concurrently.run(10, () -> catalog.registerItem(staff, item("赤バラ"))), SAME_NAME);
    assertOnlyOneOk(
        Concurrently.run(
            10, () -> catalog.registerBouquet(staff, bouquet("春の花束", "3000", itemId, "1"))),
        SAME_NAME);

    assertThat(countOf("catalog.item")).isEqualTo(2);
    assertThat(countOf("catalog.bouquet")).isEqualTo(1);
    assertThat(output).doesNotContain("kind=fault");
    assertThat(output.getAll().lines().filter(line -> line.contains("fields=[name:DUPLICATE]")))
        .hasSize(18);
  }

  @Test
  void 登録と修正が同時に同じ名前を使うと_後の方を断り_最後の操作の日時は延びる(CapturedOutput output) throws Exception {
    String itemId = String.valueOf(shop.item("ひまわり"));
    testClock.set(TestClock.DEFAULT_NOW.plusSeconds(2));

    try (var held =
        new HeldChange(
            jdbc,
            """
            insert into catalog.item
              (name, shelf_life_days, purchase_unit, lead_time_days, supplier_name)
            values ('赤バラ', 5, 10, 2, 'A 生花')
            """)) {
      assertThat(afterWaiting(held, () -> catalog.changeItem(staff, itemId, "1", item("赤バラ"))))
          .isEqualTo(SAME_NAME);
    }

    assertThat(
            jdbc.queryForObject(
                "select last_activity_at from accounts.login_session", OffsetDateTime.class))
        .isAtSameInstantAs(TestClock.DEFAULT_NOW.plusSeconds(2));
    assertThat(output).containsOnlyOnce("kind=refusal").doesNotContain("kind=fault");
  }

  @Test
  void 修正が先なら_切り替えは終わるのを待って_修正の後の状態に効く() throws Exception {
    String bouquetId = String.valueOf(shop.bouquet("春の花束", 3000));
    jdbc.update("update catalog.bouquet set sale_status = 'STOPPED'");

    try (var held =
        new HeldChange(
            jdbc,
            "update catalog.bouquet set sale_status = 'ON_SALE', revision = 2, price = 4000")) {
      assertThat(afterWaiting(held, () -> catalog.changeSaleStatus(staff, bouquetId, "STOPPED")))
          .isEqualTo(Result.ok(SaleStatus.STOPPED));
    }

    assertThat(
            jdbc.queryForMap("select sale_status, revision, price from catalog.bouquet").values())
        .containsExactly("STOPPED", 3, 4000);
  }

  @Test
  void 状態の変わる切り替えが先なら_修正は断られ_変わらない切り替えが先なら通る() throws Exception {
    String bouquetId = String.valueOf(shop.bouquet("春の花束", 3000));
    long itemId = shop.item("赤バラ");
    BouquetRegistration change = bouquet("夏の花束", "4000", itemId, "1");

    try (var unchanged = new HeldChange(jdbc, "select 1 from catalog.bouquet for no key update")) {
      assertThat(
              afterWaiting(unchanged, () -> catalog.changeBouquet(staff, bouquetId, "1", change)))
          .isInstanceOf(Result.Ok.class);
    }
    try (var changed =
        new HeldChange(
            jdbc, "update catalog.bouquet set sale_status = 'STOPPED', revision = revision + 1")) {
      assertThat(afterWaiting(changed, () -> catalog.changeBouquet(staff, bouquetId, "2", change)))
          .isEqualTo(ALREADY_UPDATED);
    }
  }

  @Test
  void ほかの保存が終わらなければ_2_秒ほどで故障になり_何も変わらない(CapturedOutput output) throws Exception {
    String bouquetId = String.valueOf(shop.bouquet("春の花束", 3000));
    long itemId = shop.item("赤バラ");

    try (var held = new HeldChange(jdbc, "select 1 from catalog.bouquet for no key update");
        var executor = Executors.newSingleThreadExecutor()) {
      long startedAt = System.nanoTime();
      var change =
          executor.submit(() ->
              catalog.changeBouquet(staff, bouquetId, "1", bouquet("夏の花束", "4000", itemId, "1")));
      held.awaitWaiting(1);
      assertThat(change.get()).isEqualTo(Result.failed());
      assertThat(Duration.ofNanos(System.nanoTime() - startedAt))
          .isBetween(Duration.ofSeconds(2), Duration.ofSeconds(5));
      assertThat(catalog.changeSaleStatus(staff, bouquetId, "STOPPED")).isEqualTo(Result.failed());
    }

    assertThat(jdbc.queryForMap("select name, sale_status, revision from catalog.bouquet").values())
        .containsExactly("春の花束", "ON_SALE", 1);
    assertThat(output).contains("kind=fault").doesNotContain("kind=change");
  }

  @Test
  void プログラムを_2_つ動かしても_同時の修正と同じ名前を見つける() throws InterruptedException {
    try (var database = TestPostgres.create()) {
      database.start();
      try (var first = new RunningShop(database);
          var second = new RunningShop(database)) {
        SessionToken token = first.bean(TestAccounts.class).loggedInStaff(Role.values());
        String itemId = String.valueOf(first.bean(TestShop.class).item("ひまわり"));
        List<CatalogScreen> programs =
            List.of(first.bean(CatalogScreen.class), second.bean(CatalogScreen.class));

        assertOnlyOneOk(
            Concurrently.run(
                2,
                () -> {
                  int turn = number.getAndIncrement();
                  return programs.get(turn % 2).changeItem(token, itemId, "1", item("単品 " + turn));
                }),
            ALREADY_UPDATED);
        assertOnlyOneOk(
            Concurrently.run(
                2,
                () -> programs.get(number.getAndIncrement() % 2).registerItem(token, item("赤バラ"))),
            SAME_NAME);
      }
    }
  }

  /** 操作が待つことを確かめてから、先の操作を保存し、後の操作の結果を返します。 */
  private static <T> T afterWaiting(HeldChange held, Callable<T> operation) throws Exception {
    try (var executor = Executors.newSingleThreadExecutor()) {
      var result = executor.submit(operation);
      held.awaitWaiting(1);
      held.commit();
      return result.get();
    }
  }

  private static void assertOnlyOneOk(List<? extends Result<?>> results, Result<?> others) {
    assertThat(results).filteredOn(Result.Ok.class::isInstance).hasSize(1);
    assertThat(results)
        .filteredOn(result -> !(result instanceof Result.Ok))
        .hasSize(results.size() - 1)
        .allSatisfy(result -> assertThat(result).isEqualTo(others));
  }

  private static ItemRegistration item(String name) {
    return new ItemRegistration(name, "5", "10", "2", "A 生花");
  }

  private static BouquetRegistration bouquet(
      String name, String price, long itemId, String quantity) {
    return new BouquetRegistration(
        name,
        price,
        "ON_SALE",
        List.of(new BouquetRegistration.Line(String.valueOf(itemId), quantity)));
  }
}
