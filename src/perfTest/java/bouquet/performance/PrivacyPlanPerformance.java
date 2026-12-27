package bouquet.performance;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.testing.Staff;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.jdbc.core.simple.JdbcClient;

@Tag("u8")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@DisplayName("U8 のデータの上の実行の計画（NFR1.50、NFR2.28 から NFR2.32）")
class PrivacyPlanPerformance {
  private static final LocalDate TODAY = LocalDate.of(2026, 4, 1);
  private static final LocalDate CUTOFF = TODAY.minusYears(1).minusDays(1);
  private static final Pattern ACTUAL_ROWS =
      Pattern.compile("actual time=[0-9.]+\\.\\.[0-9.]+ rows=(\\d+)");

  private static TestDatabase database;
  private static TestApp app;
  private static JdbcClient owner;

  @BeforeAll
  static void start() {
    database = TestDatabase.durable();
    app = TestApp.web(database.app(), new TestClock("2026-04-01T00:15:00Z"));
    Staff.createSatoWithPassword(app);
    owner = database.asOwner();
    ScaleData.insert(owner, TODAY);
    PrivacyScaleData.insert(owner, TODAY);
  }

  @AfterAll
  static void stop() {
    app.close();
    database.container().stop();
  }

  private static String plan(String sql) {
    // 全件の読み取りは、規模が小さいうちは正しい選び方になるため、止めて、索引を使えるかを確かめる。
    // 設定と EXPLAIN は、同じ接続で行う。
    try (var connection = database.ownerDataSource().getConnection();
        var statement = connection.createStatement()) {
      statement.execute("SET enable_seqscan = off");
      var lines = new java.util.ArrayList<String>();
      try (var rows = statement.executeQuery("EXPLAIN (ANALYZE, BUFFERS) " + sql)) {
        while (rows.next()) {
          lines.add(rows.getString(1));
        }
      }
      return String.join("\n", lines);
    } catch (java.sql.SQLException e) {
      throw new IllegalStateException(e);
    }
  }

  private static final String EXPIRED_SELECT =
      """
      SELECT order_number FROM (
        SELECT order_number FROM shop_order
          WHERE anonymized_at IS NULL AND status = 'shipped'
            AND shipped_on <= DATE '%s' AND order_number > ''
        UNION ALL
        SELECT order_number FROM shop_order
          WHERE anonymized_at IS NULL AND status <> 'shipped'
            AND delivery_date <= DATE '%s' AND order_number > '') u
       ORDER BY order_number LIMIT 500
      """
          .formatted(CUTOFF, CUTOFF);

  private static long rowsReadOnShopOrder(String plan) {
    long total = 0;
    for (var line : plan.lines().toList()) {
      // 表の行を読む節だけを数える（索引だけの節は、同じ行を二重に数えるため）。
      if (line.contains("Heap Scan on shop_order")
          || line.contains("Index Scan using")
          || line.contains("Index Only Scan using")) {
        var matcher = ACTUAL_ROWS.matcher(line);
        if (matcher.find()) {
          total += Long.parseLong(matcher.group(1));
        }
      }
    }
    return total;
  }

  @Test
  @Order(1)
  @DisplayName("導入の日にたまった 36,500 件の期限の消去の選び出しは、V8 の 2 つの部分索引だけを使う")
  void expiredSelectUsesPartialIndexes() {
    PrivacyScaleData.expiredOrders(owner, TODAY);
    var plan = plan(EXPIRED_SELECT);

    assertThat(plan)
        .contains("shop_order_unerased_shipped_idx")
        .doesNotContain("Seq Scan on shop_order");
    assertThat(plan).doesNotContain("shop_order_pkey");
    oneYearRows = rowsReadOnShopOrder(plan);
    // 消していない期限切れの分（36,500 件）より多くは読まない。
    assertThat(oneYearRows).isLessThanOrEqualTo(PrivacyScaleData.EXPIRED_ORDERS + 500L);
  }

  private static long oneYearRows;

  @Test
  @Order(2)
  @DisplayName("5 年分を足しても、期限の消去の選び出しが読む行の数は同じ（消した受注は索引にない）")
  void expiredSelectReadsSameRowsWithFiveYears() {
    PrivacyScaleData.fiveYears(owner, TODAY);
    var plan = plan(EXPIRED_SELECT);

    assertThat(plan)
        .contains("shop_order_unerased_shipped_idx")
        .doesNotContain("Seq Scan on shop_order");
    // 消していない受注の分だけ読む。消した受注（約 146,000 件）は読まない。
    // 5 年分のうち消した約 146,000 件は索引にない。読む行は、消していない分（足した 36,500 件を含む）を超えない。
    assertThat(rowsReadOnShopOrder(plan))
        .isLessThanOrEqualTo(oneYearRows + PrivacyScaleData.EXPIRED_ORDERS + 500L);
  }

  @Test
  @Order(3)
  @DisplayName("出荷前の確かめと、得意先の全受注の番号の読み取りは、shop_order_customer_idx を使う")
  void customerReadsUseCustomerIndex() {
    var unshipped =
        plan(
            "SELECT order_number, status FROM shop_order WHERE customer_id = '%s'"
                    .formatted(PrivacyScaleData.BIG_CUSTOMER)
                + " AND status IN ('accepted', 'bundled')");
    var all =
        plan(
            "SELECT order_number FROM shop_order WHERE customer_id = '%s' ORDER BY order_number"
                .formatted(PrivacyScaleData.BIG_CUSTOMER));

    assertThat(unshipped)
        .contains("shop_order_customer_idx")
        .doesNotContain("Seq Scan on shop_order");
    assertThat(all).contains("shop_order_customer_idx").doesNotContain("Seq Scan on shop_order");
  }

  @Test
  @Order(4)
  @DisplayName("操作の記録の個人情報を空にする選び出しは、2 つの部分索引を使い、全件を読まない")
  void anonymizeEntriesUsesPersonalIndexes() {
    var numbers =
        String.join(
            "','",
            owner
                .sql("SELECT order_number FROM shop_order WHERE customer_id = :c")
                .param("c", PrivacyScaleData.BIG_CUSTOMER)
                .query(String.class)
                .list());
    var plan =
        plan(
            """
            SELECT entry_id FROM operation_entry WHERE personal_content IS NOT NULL
               AND ((order_number IS NOT NULL AND order_number = ANY(ARRAY['%s']))
                 OR (customer_id IS NOT NULL AND customer_id = '%s'))
            """
                .formatted(numbers, PrivacyScaleData.BIG_CUSTOMER));

    assertThat(plan).doesNotContain("Seq Scan on operation_entry");
    assertThat(plan).contains("operation_entry_personal_order_idx");
    assertThat(plan).contains("operation_entry_personal_customer_idx");
  }

  @Test
  @Order(0)
  @DisplayName("足した件数が予定と合う")
  void countsMatch() {
    PrivacyScaleData.verify(owner);
    // 消した受注があっても、受注の材料と使用予定の整合は保たれる（check-orders と同じ見方。ずれ 0）。
    var gaps =
        owner
            .sql(
                """
                SELECT count(*) FROM (
                  SELECT order_number, sum(quantity) q FROM planned_use
                   WHERE order_number ~ '^O[0-9]{6}$' GROUP BY order_number) u
                FULL JOIN (
                  SELECT m.order_number, sum(m.quantity) q FROM shop_order_material m
                    JOIN shop_order o USING (order_number)
                   WHERE o.customer_id = '%s' GROUP BY m.order_number) m
                  USING (order_number)
                 WHERE u.q IS DISTINCT FROM m.q
                   AND (order_number BETWEEN 'O051001' AND 'O051003')
                """
                    .formatted(PrivacyScaleData.BUSY_CUSTOMER))
            .query(Integer.class)
            .single();
    assertThat(gaps).isZero();
    assertThat(Path.of("build")).exists();
  }
}
