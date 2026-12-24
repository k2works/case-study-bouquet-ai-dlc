package com.bouquet.inventory.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.inventory.parts.ArrivalQuantity;
import com.bouquet.inventory.parts.InventoryParts;
import com.bouquet.inventory.parts.LotQuantity;
import com.bouquet.inventory.parts.StockReading;
import com.bouquet.testing.Concurrently;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.HeldChange;
import com.bouquet.testing.TestShop;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/** 在庫と入荷予定を読む契約 C6 を確かめます（BR25.3、NFR8.47）。 */
@Tag("u5")
class InventoryPartsTest extends DatabaseTest {

  private static final LocalDate TO = LocalDate.parse("2026-12-28");

  @Autowired private InventoryParts parts;
  @Autowired private TestShop shop;
  @Autowired private PlatformTransactionManager transactions;

  @Test
  void 一度も数えていない単品は_数えた日がなく_在庫も入荷予定も空である() {
    long itemId = shop.item("赤バラ");

    StockReading reading = parts.stockAndArrivals(itemId, TO);

    assertThat(reading.countedOn()).isNull();
    assertThat(reading.lots()).isEmpty();
    assertThat(reading.arrivals()).isEmpty();
  }

  @Test
  void 存在しない単品も_空を返す() {
    StockReading reading = parts.stockAndArrivals(999, TO);

    assertThat(reading.countedOn()).isNull();
    assertThat(reading.lots()).isEmpty();
    assertThat(reading.arrivals()).isEmpty();
  }

  @Test
  void 数えた日と_入荷日ごとの在庫と_数えた日以降_to_までの入荷予定を返す() {
    long itemId = shop.item("赤バラ");
    StockRows.stock(jdbc, itemId, "2026-12-21", 2);
    StockRows.lot(jdbc, itemId, "2026-12-19", 5);
    StockRows.lot(jdbc, itemId, "2026-12-18", 0);
    StockRows.arrival(jdbc, itemId, "2026-12-20", 1);
    StockRows.arrival(jdbc, itemId, "2026-12-21", 2);
    StockRows.arrival(jdbc, itemId, "2026-12-28", 3);
    StockRows.arrival(jdbc, itemId, "2026-12-29", 4);

    StockReading reading = parts.stockAndArrivals(itemId, TO);

    assertThat(reading.countedOn()).isEqualTo(LocalDate.parse("2026-12-21"));
    assertThat(reading.lots())
        .containsExactly(
            new LotQuantity(LocalDate.parse("2026-12-18"), 0),
            new LotQuantity(LocalDate.parse("2026-12-19"), 5));
    assertThat(reading.arrivals())
        .containsExactly(
            new ArrivalQuantity(LocalDate.parse("2026-12-21"), 2),
            new ArrivalQuantity(LocalDate.parse("2026-12-28"), 3));
  }

  @Test
  void to_が数えた日より前なら_入荷予定は空である() {
    long itemId = shop.item("赤バラ");
    StockRows.stock(jdbc, itemId, "2026-12-21", 1);
    StockRows.arrival(jdbc, itemId, "2026-12-22", 1);

    StockReading reading = parts.stockAndArrivals(itemId, LocalDate.parse("2026-12-20"));

    assertThat(reading.countedOn()).isEqualTo(LocalDate.parse("2026-12-21"));
    assertThat(reading.arrivals()).isEmpty();
  }

  @Test
  void 数えた日の前の入荷予定は返さない_数え直しで数えた日を前に直すと返る() {
    long itemId = shop.item("赤バラ");
    StockRows.stock(jdbc, itemId, "2026-12-21", 1);
    StockRows.arrival(jdbc, itemId, "2026-12-19", 7);
    assertThat(parts.stockAndArrivals(itemId, TO).arrivals()).isEmpty();

    jdbc.update("update inventory.item_stock set counted_on = date '2026-12-18'");

    assertThat(parts.stockAndArrivals(itemId, TO).arrivals())
        .containsExactly(new ArrivalQuantity(LocalDate.parse("2026-12-19"), 7));
  }

  @Test
  void 読んでいる間に保存が入っても_同じ時点の内容を返す() throws Exception {
    long itemId = shop.item("赤バラ");
    StockRows.stock(jdbc, itemId, "2026-12-21", 1);
    StockRows.lot(jdbc, itemId, "2026-12-19", 5);
    StockRows.arrival(jdbc, itemId, "2026-12-22", 3);

    try (HeldChange held =
        new HeldChange(jdbc, "lock table inventory.stock_lot in access exclusive mode")) {
      CompletableFuture<StockReading> reading =
          CompletableFuture.supplyAsync(() -> parts.stockAndArrivals(itemId, TO));
      held.awaitWaiting(1);
      jdbc.update("update inventory.item_stock set counted_on = date '2026-12-22', version = 2");
      StockRows.arrival(jdbc, itemId, "2026-12-23", 9);
      held.commit();

      StockReading read = reading.get();
      assertThat(read.countedOn()).isEqualTo(LocalDate.parse("2026-12-21"));
      assertThat(read.arrivals())
          .containsExactly(new ArrivalQuantity(LocalDate.parse("2026-12-22"), 3));
    }
  }

  @Test
  @Tag("u6")
  void 外側の取引_read_committed_の中から呼んでも_同じ時点の内容を返す() throws Exception {
    long itemId = shop.item("赤バラ");
    StockRows.stock(jdbc, itemId, "2026-12-21", 1);
    StockRows.lot(jdbc, itemId, "2026-12-19", 5);
    StockRows.arrival(jdbc, itemId, "2026-12-22", 3);

    try (HeldChange held =
        new HeldChange(jdbc, "lock table inventory.stock_lot in access exclusive mode")) {
      CompletableFuture<StockReading> reading =
          CompletableFuture.supplyAsync(() -> inOuterTransaction(itemId));
      held.awaitWaiting(1);
      jdbc.update("update inventory.item_stock set counted_on = date '2026-12-22', version = 2");
      StockRows.arrival(jdbc, itemId, "2026-12-23", 9);
      held.commit();

      StockReading read = reading.get();
      assertThat(read.countedOn()).isEqualTo(LocalDate.parse("2026-12-21"));
      assertThat(read.arrivals())
          .containsExactly(new ArrivalQuantity(LocalDate.parse("2026-12-22"), 3));
    }
  }

  @Test
  @Tag("u6")
  void 外側の取引の中から_4_並列で呼んでも_接続が尽きない() throws Exception {
    long itemId = shop.item("赤バラ");
    StockRows.stock(jdbc, itemId, "2026-12-21", 1);
    StockRows.lot(jdbc, itemId, "2026-12-19", 5);

    List<StockReading> readings = Concurrently.run(4, () -> inOuterTransaction(itemId));

    assertThat(readings).hasSize(4).allSatisfy(read -> assertThat(read.lots()).hasSize(1));
    assertThat(connectionsInUse()).isZero();
  }

  private StockReading inOuterTransaction(long itemId) {
    TransactionTemplate outer = new TransactionTemplate(transactions);
    outer.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    return outer.execute(status -> parts.stockAndArrivals(itemId, TO));
  }

  @Test
  void 読み取りは_書き込みの命令を動かさない() {
    long itemId = shop.item("赤バラ");
    StockRows.stock(jdbc, itemId, "2026-12-21", 1);

    assertThat(queryCounter.writesDuring(() -> parts.stockAndArrivals(itemId, TO))).isEmpty();
  }
}
