package bouquet.stockplanning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bouquet.stockplanning.StockChange.Kind;
import bouquet.stockplanning.StockLot.Origin;
import bouquet.testing.Fixtures;
import bouquet.testing.TestDatabase;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;

@Tag("u3")
@DisplayName("入荷分と増減の読み書き（BR14.3、BR15.5、BR15.6、BR16、NFR7.6、NFR7.7、NFR9.9）")
class StockMovementStoreTest {
  private static final LocalDate TODAY = LocalDate.of(2026, 4, 1);

  private static TestDatabase database;
  private static StockStore store;

  @BeforeAll
  static void start() {
    database = TestDatabase.migrated();
    store = new StockStore(database.asApp());
  }

  @BeforeEach
  void clear() {
    Fixtures.clearBusinessData(database.asOwner());
    Fixtures.item(database.asOwner(), "BA001", 3);
    Fixtures.item(database.asOwner(), "KA001", 5);
  }

  private static StockLot lot(
      String id, String item, LocalDate arrival, int received, int remaining, Origin origin) {
    return new StockLot(
        id,
        item,
        arrival,
        arrival.plusDays(3),
        received,
        remaining,
        origin,
        origin == Origin.PURCHASE ? "P-" + id : null,
        1);
  }

  private static StockChange change(
      String id, String lotId, Kind kind, int quantity, int before, LocalDate date, String key) {
    return new StockChange(
        id,
        lotId,
        kind,
        quantity,
        before,
        before + quantity,
        date,
        "sato",
        Instant.parse("2026-04-01T00:00:00Z"),
        key);
  }

  @Test
  @DisplayName("入荷分は、版が合うときだけ更新でき、版が 1 上がる。違えば何も変えない")
  void updatesLotOnlyWithSameVersion() {
    store.insertLot(lot("L1", "BA001", TODAY, 100, 100, Origin.PURCHASE));

    assertThat(store.updateLot("L1", 90, 1)).isTrue();
    assertThat(store.updateLot("L1", 10, 1)).isFalse();

    var after = store.findLot("L1").orElseThrow();
    assertThat(after.remainingQuantity()).isEqualTo(90);
    assertThat(after.version()).isEqualTo(2);
    assertThat(store.findLot("none")).isEmpty();
    assertThat(store.lockLot("L1").orElseThrow().remainingQuantity()).isEqualTo(90);
  }

  @Test
  @DisplayName("増減は印つきで足せ、印で探せ、同じ印は 2 回置けない。最後の増減を読める")
  void appendsChangeWithSubmissionKey() {
    store.insertLot(lot("L1", "BA001", TODAY, 100, 100, Origin.PURCHASE));
    store.insertChange(change("C1", "L1", Kind.RECEIVED, 100, 0, TODAY, null));
    var disposed = change("C2", "L1", Kind.DISPOSED, -10, 100, TODAY, "key-1");
    store.insertChange(disposed);

    assertThat(store.findChangeByKey("key-1")).contains(disposed);
    assertThat(store.findChangeByKey("none")).isEmpty();
    assertThat(store.lastChangeOf("L1")).contains(disposed);
    assertThatThrownBy(
            () -> store.insertChange(change("C3", "L1", Kind.DISPOSED, -1, 90, TODAY, "key-1")))
        .isInstanceOf(DuplicateKeyException.class);
    store.insertChange(change("C4", "L1", Kind.DISPOSED, -1, 90, TODAY, null));
    store.insertChange(change("C5", "L1", Kind.DISPOSED, -1, 89, TODAY, null));
    assertThat(store.findChangeByKey("key-1")).contains(disposed);
  }

  @Test
  @DisplayName("単品の入荷分は、残りのあるものだけを、入荷日の古い順に読む")
  void readsRemainingLotsOfItem() {
    store.insertLot(lot("L2", "BA001", TODAY, 100, 30, Origin.PURCHASE));
    store.insertLot(lot("L1", "BA001", TODAY.minusDays(1), 100, 20, Origin.INITIAL));
    store.insertLot(lot("L3", "BA001", TODAY.minusDays(5), 100, 0, Origin.PURCHASE));
    store.insertLot(lot("L4", "KA001", TODAY, 100, 40, Origin.PURCHASE));

    assertThat(store.readLotsOfItem("BA001"))
        .extracting(StockLot::lotId)
        .containsExactly("L1", "L2");
  }

  @Test
  @DisplayName("期限が来た入荷分は、期限が今日以前で残りのあるものを、期限の古い順に、1 ページずつ読む")
  void readsExpiredLotsInOrder() {
    store.insertLot(lot("L1", "BA001", TODAY.minusDays(3), 100, 10, Origin.PURCHASE));
    store.insertLot(lot("L2", "BA001", TODAY.minusDays(10), 100, 5, Origin.PURCHASE));
    store.insertLot(lot("L3", "KA001", TODAY.minusDays(3), 100, 0, Origin.PURCHASE));
    store.insertLot(lot("L4", "KA001", TODAY, 100, 7, Origin.PURCHASE));

    assertThat(store.countExpiredLots(TODAY)).isEqualTo(2);
    assertThat(store.readExpiredLots(TODAY, 50, 0))
        .extracting(StockLot::lotId)
        .containsExactly("L2", "L1");
    assertThat(store.readExpiredLots(TODAY, 1, 1))
        .extracting(StockLot::lotId)
        .containsExactly("L1");
  }

  @Test
  @DisplayName("廃棄率の材料は、発注した入荷分だけを、期間の両端の日を含めて、単品ごとに数える")
  void sumsRateMaterialsOfPurchasedLots() {
    var from = TODAY.minusDays(6);
    store.insertLot(lot("L1", "BA001", from, 100, 80, Origin.PURCHASE));
    store.insertLot(lot("L2", "BA001", TODAY, 50, 50, Origin.PURCHASE));
    store.insertLot(lot("L3", "BA001", TODAY.minusDays(7), 40, 40, Origin.PURCHASE));
    store.insertLot(lot("L4", "BA001", TODAY, 30, 30, Origin.INITIAL));
    store.insertLot(lot("L5", "KA001", TODAY, 10, 10, Origin.PURCHASE));
    store.insertChange(change("C1", "L1", Kind.DISPOSED, -15, 100, from, null));
    store.insertChange(change("C2", "L1", Kind.DAMAGED, -5, 85, TODAY, null));
    store.insertChange(change("C3", "L1", Kind.MISCOUNTED, -3, 80, TODAY, null));
    store.insertChange(change("C4", "L3", Kind.DISPOSED, -4, 40, TODAY, null));
    store.insertChange(change("C5", "L4", Kind.DISPOSED, -6, 30, TODAY, null));
    store.insertChange(change("C6", "L1", Kind.DISPOSED, -9, 80, from.minusDays(1), null));

    assertThat(store.sumReceived(from, TODAY)).isEqualTo(Map.of("BA001", 150, "KA001", 10));
    assertThat(store.sumDisposed(from, TODAY)).isEqualTo(Map.of("BA001", 24));
  }

  @Test
  @DisplayName("受注の使用予定と、日ごとの受注番号を読める")
  void readsOrdersOfUses() {
    store.insertPlannedUse("U1", "J-2", TODAY, new ItemQuantity("BA001", 5));
    store.insertPlannedUse("U2", "J-1", TODAY, new ItemQuantity("BA001", 7));
    store.insertPlannedUse("U3", "J-1", TODAY.plusDays(1), new ItemQuantity("KA001", 2));
    store.insertPlannedUse("U4", "J-0", TODAY.minusDays(1), new ItemQuantity("BA001", 1));

    assertThat(store.readUsesOfOrder("J-1"))
        .containsExactlyInAnyOrder(
            new PlannedUse("J-1", "BA001", TODAY, 7),
            new PlannedUse("J-1", "KA001", TODAY.plusDays(1), 2));
    assertThat(store.readOrderNumbers(List.of("BA001"), TODAY))
        .containsExactly(new OrderUse("BA001", TODAY, "J-1"), new OrderUse("BA001", TODAY, "J-2"));
  }

  @Test
  @DisplayName("入荷分の残りは、増減の合計と一致する")
  void balancesLotAndChanges() {
    store.insertLot(lot("L1", "BA001", TODAY, 100, 100, Origin.PURCHASE));
    store.insertChange(change("C1", "L1", Kind.RECEIVED, 100, 0, TODAY, null));
    store.insertChange(change("C2", "L1", Kind.DISPOSED, -10, 100, TODAY, "k"));
    store.updateLot("L1", 90, 1);

    assertThat(store.lotsOutOfBalance()).isEmpty();
    store.updateLot("L1", 80, 2);
    assertThat(store.lotsOutOfBalance()).containsExactly("L1");
  }
}
