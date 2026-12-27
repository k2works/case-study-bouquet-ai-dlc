package bouquet.performance;

import bouquet.privacy.LedgerScale;
import bouquet.privacy.backup.BackupManifest;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * U8 の規模のデータ（NFR2.28 から NFR2.32）。{@link ScaleData#insert} の後に足す。U1 から U7 の測定の件数は変えない。
 *
 * <p>乱数を使わず、番号から決める。{@code ledger/} と {@code backups/} は、呼ぶ側が渡す一時のディレクトリ。
 */
final class PrivacyScaleData {
  /** U8 が足す件数（足す前の件数との差）。表の名前（と条件）と、足す件数。 */
  static final Map<String, Integer> ADDED = new LinkedHashMap<>();

  /** 1,000 件の受注を持つ得意先（出荷済みが大半）。 */
  static final String BIG_CUSTOMER = "%032x".formatted(0xA0000001L);

  /** 出荷前の受注を持つ得意先。 */
  static final String BUSY_CUSTOMER = "%032x".formatted(0xA0000002L);

  static final int LEDGER_STANDARD = 100;
  static final int LEDGER_MEASURED = 1_000;
  static final int BACKUPS = 40;
  static final int EXPIRED_ORDERS = 36_500;
  static final int FIVE_YEARS_ORDERS = 182_500;

  static {
    ADDED.put("operation_entry WHERE entry_id LIKE 'LOADU8-%'", 292_000);
    ADDED.put(
        "operation_entry WHERE entry_id LIKE 'LOADU8-%' AND personal_content IS NOT NULL", 109_500);
    ADDED.put("shop_order WHERE customer_id = '" + BIG_CUSTOMER + "'", 1_000);
    ADDED.put("shop_order WHERE customer_id = '" + BUSY_CUSTOMER + "'", 3);
    ADDED.put("shop_order WHERE anonymized_at IS NOT NULL", 100);
  }

  private static final DateTimeFormatter STAMP =
      DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneId.of("Asia/Tokyo"));

  private PrivacyScaleData() {}

  /** 操作の記録、得意先 2 人の受注、消した受注を足す。 */
  static void insert(JdbcClient owner, LocalDate today) {
    owner
        .sql(
            """
            INSERT INTO operation_entry
              (entry_id, occurred_at, actor_kind, staff_id, operation_kind, target_kind,
               target_id, order_number, customer_id, content, personal_content)
            SELECT 'LOADU8-' || o.order_number || '-' || k, o.ordered_at + k * interval '1 minute',
                   'staff', 'sato', 'order.cancelled', '受注', o.order_number, o.order_number,
                   o.customer_id, '規模のデータ', CASE WHEN k <= 3 THEN 'LOAD-個人情報' END
              FROM shop_order o, generate_series(1, 8) k
             WHERE o.order_number <= 'O036500'
            """)
        .update();
    for (var customer : new String[] {BIG_CUSTOMER, BUSY_CUSTOMER}) {
      owner
          .sql(
              """
              INSERT INTO customer (customer_id, name, email, password_proof, is_active, created_at)
              SELECT :id, 'LOAD-得意先 ' || :id, 'load-' || :id || '@example.com',
                     sato.password_proof, true, :today::date - 400
                FROM staff_member sato WHERE sato.staff_id = 'sato'
              """)
          .param("id", customer)
          .param("today", today.toString())
          .update();
    }
    // 1,000 件。950 件が出荷済み、50 件が取り消し。
    insertOrders(owner, today, BIG_CUSTOMER, 50_001, 1_000, "n % 20 = 0", "cancelled", "shipped");
    // 出荷前の受注を持つ得意先: 受付済み 2 件（使用予定と材料つき）と出荷済み 1 件。
    insertOrders(owner, today, BUSY_CUSTOMER, 51_001, 3, "n <= 2", "accepted", "shipped");
    owner
        .sql(
            """
            INSERT INTO planned_use (planned_use_id, order_number, item_code, ship_date, quantity)
            SELECT 'LOADU8-' || order_number, order_number, 'LOAD-000', ship_date, 2
              FROM shop_order WHERE customer_id = :c AND status = 'accepted'
            """)
        .param("c", BUSY_CUSTOMER)
        .update();
    owner
        .sql(
            """
            INSERT INTO shop_order_material (order_number, item_code, quantity)
            SELECT order_number, 'LOAD-000', 2 FROM shop_order
             WHERE customer_id = :c AND status = 'accepted'
            """)
        .param("c", BUSY_CUSTOMER)
        .update();
    // 消した受注 100 件（V5 の CHECK を満たす形）。
    owner
        .sql(
            """
            INSERT INTO shop_order
              (order_number, customer_id, submission_key, product_code, product_name, price,
               delivery_date, ship_date, status, ordered_at, shipped_on, anonymized_at, version)
            SELECT 'O' || lpad((52000 + n)::text, 6, '0'), lpad(to_hex(n), 32, '0'),
                   'LOADU8-K-' || (52000 + n), 'LOAD-P000', 'LOAD-商品 0', 3300,
                   :today::date - 1000 + 1, :today::date - 1000, 'shipped',
                   (:today::date - 1003 + time '12:00') AT TIME ZONE 'Asia/Tokyo',
                   :today::date - 1000, now(), 2
              FROM generate_series(1, 100) n
            """)
        .param("today", today.toString())
        .update();
    owner.sql("ANALYZE").update();
  }

  /** 測るための標準の得意先（受注 3 件、すべて出荷済み、操作の記録 24 行）。番号は 0xB0000000 から。 */
  static void standardCustomers(JdbcClient owner, LocalDate today, int count) {
    owner
        .sql(
            """
            INSERT INTO customer (customer_id, name, email, password_proof, is_active, created_at)
            SELECT lpad(to_hex(x'B0000000'::bigint + n), 32, '0'), 'LOAD-標準 ' || n,
                   'load-std-' || n || '@example.com', sato.password_proof, true, :today::date - 400
              FROM generate_series(1, :count) n, staff_member sato WHERE sato.staff_id = 'sato'
            """)
        .param("today", today.toString())
        .param("count", count)
        .update();
    for (var n = 1; n <= count; n++) {
      insertOrders(
          owner,
          today,
          standardCustomer(n),
          60_001 + (n - 1) * 3,
          3,
          "false",
          "shipped",
          "shipped");
    }
    owner
        .sql(
            """
            INSERT INTO operation_entry
              (entry_id, occurred_at, actor_kind, staff_id, operation_kind, target_kind,
               target_id, order_number, customer_id, content, personal_content)
            SELECT 'LOADSTD-' || o.order_number || '-' || k, o.ordered_at + k * interval '1 minute',
                   'staff', 'sato', 'order.cancelled', '受注', o.order_number, o.order_number,
                   o.customer_id, '規模のデータ', CASE WHEN k <= 3 THEN 'LOAD-個人情報' END
              FROM shop_order o, generate_series(1, 8) k
             WHERE o.order_number >= 'O060001' AND o.order_number < 'O070000'
            """)
        .update();
  }

  /** 標準の得意先 n の番号。 */
  static String standardCustomer(int n) {
    return "%032x".formatted(0xB0000000L + n);
  }

  /** 受注の多い得意先（BIG）の操作の記録 8 行ずつ（受注 1,000 件で 8,000 行）。 */
  static void bigCustomerEntries(JdbcClient owner) {
    owner
        .sql(
            """
            INSERT INTO operation_entry
              (entry_id, occurred_at, actor_kind, staff_id, operation_kind, target_kind,
               target_id, order_number, customer_id, content, personal_content)
            SELECT 'LOADBIG-' || o.order_number || '-' || k, o.ordered_at + k * interval '1 minute',
                   'staff', 'sato', 'order.cancelled', '受注', o.order_number, o.order_number,
                   o.customer_id, '規模のデータ', CASE WHEN k <= 3 THEN 'LOAD-個人情報' END
              FROM shop_order o, generate_series(1, 8) k
             WHERE o.customer_id = :c
            """)
        .param("c", BIG_CUSTOMER)
        .update();
  }

  static void insertOrders(
      JdbcClient owner,
      LocalDate today,
      String customer,
      int first,
      int count,
      String specialCondition,
      String specialStatus,
      String normalStatus) {
    owner
        .sql(
            """
            INSERT INTO shop_order
              (order_number, customer_id, submission_key, product_code, product_name, price,
               delivery_date, ship_date, recipient_name, recipient_address, recipient_phone,
               sender_name, message, status, ordered_at, shipped_on, version)
            SELECT 'O' || lpad((:first + n - 1)::text, 6, '0'), :customer, 'LOADU8-K-' || (:first + n - 1),
                   'LOAD-P000', 'LOAD-商品 0', 3300,
                   CASE WHEN s = 'accepted' THEN :today::date + 6 ELSE :today::date - 30 - n % 300 + 1 END,
                   CASE WHEN s = 'accepted' THEN :today::date + 5 ELSE :today::date - 30 - n % 300 END,
                   'LOAD-届け先', '東京都千代田区 1-1', '0312345678', 'LOAD-贈り主', '規模のデータ', s,
                   (:today::date - 40 - n % 300 + time '12:00') AT TIME ZONE 'Asia/Tokyo',
                   CASE WHEN s = 'shipped' THEN :today::date - 30 - n % 300 END, 1
              FROM (SELECT n, CASE WHEN @COND@ THEN '@SPECIAL@' ELSE '@NORMAL@' END AS s
                      FROM generate_series(1, :count) n) t
            """
                .replace("@COND@", specialCondition)
                .replace("@SPECIAL@", specialStatus)
                .replace("@NORMAL@", normalStatus))
        .param("first", first)
        .param("customer", customer)
        .param("today", today.toString())
        .param("count", count)
        .update();
  }

  /** 求めの記録を 100 件（止まったもの）。測るときは {@link #LEDGER_MEASURED} まで足す。 */
  static void writeLedger(Path ledgerDirectory, int count) {
    LedgerScale.write(ledgerDirectory, 0, count, true, Instant.parse("2026-03-30T00:00:00Z"));
  }

  /** 実際の控え 1 つを、名前と一覧の日付を替えて、{@link #BACKUPS} 個にする。 */
  static void multiplyBackups(Path directory, String realName) {
    try {
      var dump = directory.resolve(realName + ".dump");
      var manifest =
          BackupManifest.parse(Files.readString(directory.resolve(realName + ".dump.json")))
              .orElseThrow();
      var base = Instant.parse(manifest.createdAt());
      for (var n = 1; n < BACKUPS; n++) {
        var at = base.minusSeconds(86_400L * n);
        var name = "bouquet-" + STAMP.format(at);
        Files.copy(dump, directory.resolve(name + ".dump"));
        var copy =
            new BackupManifest(
                name + ".dump",
                manifest.kind(),
                at.toString(),
                LocalDate.ofInstant(at, ZoneId.of("Asia/Tokyo")).toString(),
                manifest.appVersion(),
                manifest.schemaVersion(),
                manifest.orderCount(),
                manifest.stockLotCount(),
                manifest.stockRemainingTotal(),
                manifest.purchaseOrderCount(),
                manifest.purchaseQuantityTotal(),
                manifest.checksum(),
                manifest.sizeBytes());
        Files.writeString(
            directory.resolve(name + ".dump.json"), copy.toJson() + "\n", StandardCharsets.UTF_8);
      }
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /** 期限が過ぎた受注 36,500 件（導入の日にたまった形）。測るときだけ。 */
  static void expiredOrders(JdbcClient owner, LocalDate today) {
    insertHistory(owner, today, 100_001, EXPIRED_ORDERS, 0, 365);
  }

  /** 5 年分（受注 182,500 件、うち約 146,000 件を消した）と、在庫の増減。測るときだけ。 */
  static void fiveYears(JdbcClient owner, LocalDate today) {
    insertHistory(owner, today, 200_001, FIVE_YEARS_ORDERS, 80, 5 * 365);
    owner
        .sql(
            """
            INSERT INTO stock_change
              (stock_change_id, lot_id, kind, quantity, quantity_before, quantity_after,
               business_date, staff_id, recorded_at)
            SELECT 'LOADU8-S-' || n,
                   'LOAD-LOAD-' || lpad((n % 100)::text, 3, '0') || '-' || (n / 100 % 365),
                   'miscounted', 1, 100, 101, :today::date - n % 1825, 'sato', now()
              FROM generate_series(1, 1825000) n
            """)
        .param("today", today.toString())
        .update();
    owner.sql("ANALYZE").update();
  }

  static void insertHistory(
      JdbcClient owner, LocalDate today, int first, int count, int erasedPercent, int days) {
    owner
        .sql(
            """
            INSERT INTO shop_order
              (order_number, customer_id, submission_key, product_code, product_name, price,
               delivery_date, ship_date, recipient_name, recipient_address, recipient_phone,
               sender_name, message, status, ordered_at, shipped_on, anonymized_at, version)
            SELECT 'O' || lpad((:first + n)::text, 6, '0'), lpad(to_hex(n % 10000 + 1), 32, '0'),
                   'LOADU8-H-' || (:first + n), 'LOAD-P000', 'LOAD-商品 0', 3300,
                   :today::date - 400 - n % :days + 1, :today::date - 400 - n % :days,
                   CASE WHEN n % 100 < :erased THEN NULL ELSE 'LOAD-届け先' END,
                   CASE WHEN n % 100 < :erased THEN NULL ELSE '東京都千代田区 1-1' END,
                   CASE WHEN n % 100 < :erased THEN NULL ELSE '0312345678' END,
                   CASE WHEN n % 100 < :erased THEN NULL ELSE 'LOAD-贈り主' END,
                   CASE WHEN n % 100 < :erased THEN NULL ELSE '規模のデータ' END,
                   'shipped',
                   (:today::date - 403 - n % :days + time '12:00') AT TIME ZONE 'Asia/Tokyo',
                   :today::date - 400 - n % :days,
                   CASE WHEN n % 100 < :erased THEN now() END, 1
              FROM generate_series(0, :count - 1) n
            """)
        .param("first", first)
        .param("today", today.toString())
        .param("days", days)
        .param("erased", erasedPercent)
        .param("count", count)
        .update();
    owner.sql("ANALYZE").update();
  }

  /** 足した件数が予定と合うか確かめる。 */
  static void verify(JdbcClient owner) {
    ADDED.forEach((table, expected) -> {
      var actual = owner.sql("SELECT count(*) FROM " + table).query(Integer.class).single();
      if (!actual.equals(expected)) {
        throw new IllegalStateException(
            "%s の件数が予定と違います: %d件（予定 %d件）".formatted(table, actual, expected));
      }
    });
  }
}
