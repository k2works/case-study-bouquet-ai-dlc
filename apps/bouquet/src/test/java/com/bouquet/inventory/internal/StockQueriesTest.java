package com.bouquet.inventory.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.TestShop;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** 在庫の読み取りを確かめます（BR24.5、BR25.3、NFR1.28、NFR1.29）。 */
@Tag("u5")
class StockQueriesTest extends DatabaseTest {

  @Autowired private StockQueries queries;
  @Autowired private TestShop shop;

  @Test
  void 数えた単品の一覧は_単品の数に関わらず_問い合わせの回数が同じである() {
    List<Long> items = IntStream.range(0, 100).mapToObj(i -> shop.item("単品 " + i)).toList();
    items.forEach(id -> StockRows.stock(jdbc, id, "2026-12-21", 1));
    int with100 = queryCounter.countDuring(queries::counts);

    IntStream.range(100, 200)
        .mapToObj(i -> shop.item("単品 " + i))
        .forEach(id -> StockRows.stock(jdbc, id, "2026-12-20", 3));
    int[] size = new int[1];
    int with200 = queryCounter.countDuring(() -> size[0] = queries.counts().size());

    assertThat(with100).isEqualTo(1);
    assertThat(with200).isEqualTo(with100);
    assertThat(size[0]).isEqualTo(200);
  }

  @Test
  void 数えた単品の一覧は_単品の番号と数えた日を返し_数えていない単品は含まない() {
    long counted = shop.item("赤バラ");
    shop.item("白バラ");
    StockRows.stock(jdbc, counted, "2026-12-19", 4);

    assertThat(queries.counts())
        .containsExactly(new StockQueries.Counted(counted, LocalDate.parse("2026-12-19")));
  }

  @Test
  void 記録がない単品は_版_0_で_記録はなく_行も入荷予定もない() {
    long itemId = shop.item("赤バラ");

    assertThat(queries.version(itemId)).isZero();
    assertThat(queries.stock(itemId)).isEmpty();
    assertThat(queries.lots(itemId)).isEmpty();
    assertThat(queries.arrivalsFrom(itemId, LocalDate.parse("2026-12-21"))).isEmpty();
  }

  @Test
  void 記録は_版と数えた日と更新者を返す() {
    long itemId = shop.item("赤バラ");
    StockRows.stock(jdbc, itemId, "2026-12-21", 3);

    assertThat(queries.version(itemId)).isEqualTo(3);
    assertThat(queries.stock(itemId))
        .contains(
            new StoredStock(
                3,
                LocalDate.parse("2026-12-21"),
                OffsetDateTime.parse("2026-12-20T09:00:00+09:00"),
                7,
                "例 花子"));
  }

  @Test
  void 在庫の行は_入荷日の早い順に返す() {
    long itemId = shop.item("赤バラ");
    StockRows.stock(jdbc, itemId, "2026-12-21", 1);
    StockRows.lot(jdbc, itemId, "2026-12-19", 5);
    StockRows.lot(jdbc, itemId, "2026-12-17", 0);
    StockRows.lot(jdbc, itemId, "2026-12-18", 12);

    assertThat(queries.lots(itemId))
        .containsExactly(
            new StoredLot(LocalDate.parse("2026-12-17"), 0),
            new StoredLot(LocalDate.parse("2026-12-18"), 12),
            new StoredLot(LocalDate.parse("2026-12-19"), 5));
  }

  @Test
  void 入荷予定は_数えた日以降だけを読み_前の件は出ないが消えずに残る() {
    long itemId = shop.item("赤バラ");
    StockRows.stock(jdbc, itemId, "2026-12-21", 1);
    long old = StockRows.arrival(jdbc, itemId, "2026-12-20", 8);
    long sameDay = StockRows.arrival(jdbc, itemId, "2026-12-21", 9);
    long later2 = StockRows.arrival(jdbc, itemId, "2026-12-24", 3);
    long later1 = StockRows.arrival(jdbc, itemId, "2026-12-23", 4);
    long laterSame = StockRows.arrival(jdbc, itemId, "2026-12-23", 6);

    assertThat(queries.arrivalsFrom(itemId, LocalDate.parse("2026-12-21")))
        .containsExactly(
            new StoredArrival(sameDay, LocalDate.parse("2026-12-21"), 9),
            new StoredArrival(later1, LocalDate.parse("2026-12-23"), 4),
            new StoredArrival(laterSame, LocalDate.parse("2026-12-23"), 6),
            new StoredArrival(later2, LocalDate.parse("2026-12-24"), 3));
    assertThat(queries.allArrivals(itemId))
        .hasSize(5)
        .extracting(StoredArrival::arrivalId)
        .contains(old);
    assertThat(countOf("inventory.expected_arrival")).isEqualTo(5);
  }

  @Test
  void 入荷予定は_ほかの単品の件を含まない() {
    long mine = shop.item("赤バラ");
    long other = shop.item("白バラ");
    StockRows.stock(jdbc, mine, "2026-12-21", 1);
    StockRows.stock(jdbc, other, "2026-12-21", 1);
    StockRows.arrival(jdbc, other, "2026-12-22", 5);

    assertThat(queries.arrivalsFrom(mine, LocalDate.parse("2026-12-21"))).isEmpty();
    assertThat(queries.allArrivals(mine)).isEmpty();
  }

  @Test
  void 古い入荷予定が_1000_件あっても_数えた日以降の読み取りは古い件を読まない() {
    long itemId = shop.item("赤バラ");
    StockRows.stock(jdbc, itemId, "2026-12-21", 1);
    jdbc.update(
        """
        insert into inventory.expected_arrival (item_id, arrives_on, quantity)
        select ?, date '2024-01-01' + n, 1 from generate_series(1, 1000) n
        """,
        itemId);
    StockRows.arrival(jdbc, itemId, "2026-12-22", 5);

    assertThat(queries.arrivalsFrom(itemId, LocalDate.parse("2026-12-21"))).hasSize(1);
  }
}
