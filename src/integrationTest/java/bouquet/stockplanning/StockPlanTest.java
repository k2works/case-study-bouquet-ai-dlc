package bouquet.stockplanning;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.testing.Fixtures;
import bouquet.testing.TestDatabase;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/** 期間の絞り込みが、全件の読み取りにならないこと（NFR2.8、NFR1.13）。実行の計画を見る。 */
@Tag("u3")
@DisplayName("入荷分と増減の、期間の絞り込みの実行の計画（NFR2.8、NFR1.10、NFR1.13）")
class StockPlanTest {
  private static JdbcClient owner;

  @BeforeAll
  static void prepare() {
    var database = TestDatabase.migrated();
    owner = database.asOwner();
    for (var i = 1; i <= 100; i++) {
      Fixtures.item(owner, "I%03d".formatted(i), 3);
    }
    // 1 年分: 入荷分 36,500 件（残りがあるのは、直近の 1,000 件だけ）、増減 73,000 件。
    owner
        .sql(
            """
            INSERT INTO stock_lot (lot_id, item_code, arrival_date, expiry_date, received_quantity,
                remaining_quantity, origin, purchase_number)
            SELECT 'L' || n, 'I' || lpad((n % 100 + 1)::text, 3, '0'),
                   date '2025-04-01' + (n / 100), date '2025-04-04' + (n / 100), 100,
                   CASE WHEN n >= 35500 THEN 50 ELSE 0 END, 'purchase', 'P' || n
            FROM generate_series(0, 36499) AS n
            """)
        .update();
    owner
        .sql(
            """
            INSERT INTO stock_change (stock_change_id, lot_id, kind, quantity, quantity_before,
                quantity_after, business_date, staff_id, recorded_at)
            SELECT 'C' || n, 'L' || (n % 36500),
                   CASE WHEN n % 2 = 0 THEN 'received' ELSE 'disposed' END,
                   CASE WHEN n % 2 = 0 THEN 100 ELSE -1 END,
                   CASE WHEN n % 2 = 0 THEN 0 ELSE 100 END,
                   CASE WHEN n % 2 = 0 THEN 100 ELSE 99 END,
                   date '2025-04-01' + (n / 200), 'sato', now()
            FROM generate_series(0, 72999) AS n
            """)
        .update();
    owner.sql("ANALYZE").update();
  }

  private static String planOf(String sql) {
    return owner.sql("EXPLAIN " + sql).query(String.class).list().stream()
        .collect(Collectors.joining("\n"));
  }

  @Test
  @DisplayName("残りのある入荷分を単品と入荷日で引く問い合わせは、部分索引を使う")
  void readsRemainingLotsByIndex() {
    var plan =
        planOf(
            "SELECT * FROM stock_lot WHERE remaining_quantity > 0 AND item_code = 'I001'"
                + " AND arrival_date >= date '2026-03-01'");

    assertThat(plan).contains("stock_lot_arrival_remaining_idx").doesNotContain("Seq Scan");
  }

  @Test
  @DisplayName("期限が来た入荷分を引く問い合わせは、期限の索引を使う")
  void readsExpiredLotsByIndex() {
    var plan =
        planOf(
            "SELECT * FROM stock_lot WHERE remaining_quantity > 0 AND expiry_date <= date"
                + " '2026-04-01' ORDER BY expiry_date");

    assertThat(plan).contains("stock_lot_expiry_idx").doesNotContain("Seq Scan");
  }

  @Test
  @DisplayName("入荷日の期間で入荷本数を数える問い合わせは、全件を読まない")
  void sumsReceivedByArrivalIndex() {
    var plan =
        planOf(
            "SELECT item_code, sum(received_quantity) FROM stock_lot WHERE origin = 'purchase'"
                + " AND arrival_date BETWEEN date '2026-03-25' AND date '2026-03-31'"
                + " GROUP BY item_code");

    assertThat(plan).contains("stock_lot_arrival_idx").doesNotContain("Seq Scan");
  }

  @Test
  @DisplayName("廃棄の本数を業務の日付の期間で数える問い合わせは、増減の索引を使い、全件を読まない")
  void sumsDisposedByDateIndex() {
    var plan =
        planOf(
            "SELECT l.item_code, sum(-c.quantity) FROM stock_change c JOIN stock_lot l USING"
                + " (lot_id) WHERE c.kind IN ('disposed', 'damaged') AND c.business_date BETWEEN"
                + " date '2026-03-25' AND date '2026-03-31' GROUP BY l.item_code");

    assertThat(plan).containsAnyOf("stock_change_kind_date_idx", "stock_change_date_idx");
    assertThat(plan).doesNotContain("Seq Scan on stock_change");
  }
}
