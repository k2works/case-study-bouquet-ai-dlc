package com.bouquet.inventory;

import static com.bouquet.inventory.StockScenes.TODAY;
import static com.bouquet.inventory.StockScenes.empty;
import static com.bouquet.inventory.StockScenes.formOf;
import static com.bouquet.inventory.StockScenes.input;
import static com.bouquet.inventory.StockScenes.lot;
import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.inventory.screen.InventoryScreen;
import com.bouquet.inventory.screen.StockForm;
import com.bouquet.inventory.screen.StockInput;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import com.bouquet.testing.Concurrently;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.HeldChange;
import com.bouquet.testing.TestAccounts;
import com.bouquet.testing.TestShop;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** 同じ単品に、保存が同時に届いたときを確かめます（BR26.1、BR26.2、NFR8.39〜NFR8.41、NFR1.30）。 */
@Tag("u5")
@ExtendWith(OutputCaptureExtension.class)
class StockSimultaneousTest extends DatabaseTest {

  private static final Result<?> ALREADY_UPDATED = Result.refused(RefusalReason.ALREADY_UPDATED);

  @Autowired private InventoryScreen inventory;
  @Autowired private TestAccounts testAccounts;
  @Autowired private TestShop shop;

  private final AtomicInteger number = new AtomicInteger();
  private SessionToken staff;
  private String item;

  @BeforeEach
  void 仕入スタッフがログインし_単品を_1_つ作る() {
    staff = testAccounts.loggedInStaff(Role.PURCHASER);
    item = String.valueOf(shop.item("赤バラ"));
  }

  @Test
  void 同じ版での保存が_10_件届いても_1_件だけが通り_その内容だけが残る(CapturedOutput output) throws Exception {
    inventory.save(staff, item, empty(0));

    List<Result<StockForm>> results =
        Concurrently.run(10, () -> inventory.save(staff, item, oneLot(1)));

    assertOnlyOneOk(results);
    Result<StockForm> saved =
        results.stream().filter(Result.Ok.class::isInstance).findFirst().orElseThrow();
    assertThat(inventory.stockForm(staff, item)).isEqualTo(saved);
    assertThat(formOf(saved).version()).isEqualTo(2);
    assertThat(countOf("inventory.stock_lot")).isEqualTo(1);
    assertThat(output).doesNotContain("kind=fault");
  }

  @Test
  void 記録のない単品への初めての保存が_2_件同時に届いても_遅い方は_ALREADY_UPDATED_で_故障にならない(CapturedOutput output)
      throws Exception {
    List<Result<StockForm>> results =
        Concurrently.run(2, () -> inventory.save(staff, item, oneLot(0)));

    assertOnlyOneOk(results);
    assertThat(output).doesNotContain("kind=fault");
  }

  @Test
  void 記録のない単品への初めての保存が_10_件同時に届いても_1_件だけが通り_故障にならない(CapturedOutput output) throws Exception {
    List<Result<StockForm>> results =
        Concurrently.run(10, () -> inventory.save(staff, item, oneLot(0)));

    assertOnlyOneOk(results);
    assertThat(formOf(inventory.stockForm(staff, item)).version()).isEqualTo(1);
    assertThat(output).doesNotContain("kind=fault");
  }

  @Test
  void 別々の単品への保存は_同時に届いても_すべて通る() throws Exception {
    List<String> items =
        IntStream.range(0, 10).mapToObj(i -> String.valueOf(shop.item("単品 " + i))).toList();
    AtomicInteger turn = new AtomicInteger();

    List<Result<StockForm>> results =
        Concurrently.run(
            10, () -> inventory.save(staff, items.get(turn.getAndIncrement()), oneLot(0)));

    assertThat(results).allMatch(Result.Ok.class::isInstance);
    assertThat(countOf("inventory.item_stock")).isEqualTo(10);
  }

  @Test
  void 先の保存が確定するのを待ち_確定した後に_ALREADY_UPDATED_になる() throws Exception {
    inventory.save(staff, item, empty(0));

    try (HeldChange held =
        new HeldChange(
            jdbc,
            "update inventory.item_stock set version = version + 1 where item_id = " + item)) {
      CompletableFuture<Result<StockForm>> waiting =
          CompletableFuture.supplyAsync(() -> inventory.save(staff, item, oneLot(1)));
      held.awaitWaiting(1);
      assertThat(waiting).isNotDone();
      held.commit();

      assertThat(waiting.get()).isEqualTo(ALREADY_UPDATED);
    }
    assertThat(countOf("inventory.stock_lot")).isZero();
  }

  @Test
  void 別の単品の保存が確定を待っていても_ほかの単品は待たずに保存できる() throws Exception {
    String other = String.valueOf(shop.item("白バラ"));
    inventory.save(staff, item, empty(0));

    try (var _ =
        new HeldChange(
            jdbc,
            "update inventory.item_stock set version = version + 1 where item_id = " + item)) {
      Result<StockForm> saved = inventory.save(staff, other, oneLot(0));

      assertThat(saved).isInstanceOf(Result.Ok.class);
    }
  }

  /** 数量だけが違う、1 行の入力です。 */
  private StockInput oneLot(int version) {
    return input(
        version, TODAY, List.of(lot("2026-12-20", String.valueOf(number.incrementAndGet()))));
  }

  private static void assertOnlyOneOk(List<Result<StockForm>> results) {
    assertThat(results).filteredOn(Result.Ok.class::isInstance).hasSize(1);
    assertThat(results)
        .filteredOn(result -> !(result instanceof Result.Ok))
        .hasSize(results.size() - 1)
        .allSatisfy(result -> assertThat(result).isEqualTo(ALREADY_UPDATED));
  }
}
