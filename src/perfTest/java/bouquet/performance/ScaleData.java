package bouquet.performance;

import bouquet.testing.Staff;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 規模のデータ（NFR2.1、NFR2.4）。受注 1 日 100 件の 1 年分に、写真と、およそ 1 割の停止中のものを足す。
 *
 * <p>いつ作っても同じ内容になるよう、乱数を使わず番号から決める。数が多いため、業務の部品を通さずにまとめて書く。
 */
final class ScaleData {
  /** 表の名前（と条件）と、入れる件数。先に作った最初の管理者と、その記録を含む。 */
  static final Map<String, Integer> COUNTS = new LinkedHashMap<>();

  /** 停止していない単品の数。番号は LOAD-000 から続く。 */
  static final int ACTIVE_ITEMS = 90;

  /** 停止していない商品の数。番号は LOAD-P000 から続く。 */
  static final int ACTIVE_PRODUCTS = 45;

  static {
    COUNTS.put("supplier", 20);
    COUNTS.put("supplier WHERE NOT is_active", 2);
    COUNTS.put("item", 100);
    COUNTS.put("item WHERE NOT is_active", 10);
    COUNTS.put("product", 50);
    COUNTS.put("product WHERE NOT is_active", 5);
    COUNTS.put("product_photo", 150);
    COUNTS.put("product_photo WHERE detached_at IS NOT NULL", 100);
    COUNTS.put("staff_member", 10);
    COUNTS.put("stock_lot", 41_500);
    COUNTS.put("stock_lot WHERE expiry_date < DATE '2026-04-01' AND remaining_quantity > 0", 4_066);
    COUNTS.put("stock_change WHERE kind IN ('disposed', 'damaged', 'miscounted')", 15_000);
    COUNTS.put("planned_use", 109_500);
    COUNTS.put("planned_arrival", 3_000);
    COUNTS.put("operation_entry", 100_000);
  }

  private static final List<String> STATEMENTS =
      List.of(
          """
          INSERT INTO supplier (supplier_id, name, contact, is_active, updated_by, updated_at)
          SELECT 'LOAD-' || n, 'LOAD-仕入先 ' || n, '03-0000-0000', n <= 18, 'sato', now()
          FROM generate_series(1, 20) n
          """,
          // 停止中の仕入先には、使用中の単品を持たせない（BR8.3）。
          """
          INSERT INTO item
            (item_code, name, supplier_id, shelf_life_days, lead_time_days, purchase_unit,
             is_active, updated_by, updated_at)
          SELECT 'LOAD-' || lpad(n::text, 3, '0'), 'LOAD-単品 ' || n,
                 'LOAD-' || CASE WHEN n < 90 THEN n % 18 + 1 ELSE n % 2 + 19 END,
                 3 + n % 12, 1 + n % 5, 100, n < 90, 'sato', now()
          FROM generate_series(0, 99) n
          """,
          // 初めの 50 枚が商品に付き、残りの 100 枚は外れている。
          """
          INSERT INTO product_photo (photo_id, format, stored_at, detached_at)
          SELECT md5('LOAD-' || n), 'jpeg', now(), CASE WHEN n >= 50 THEN now() END
          FROM generate_series(0, 149) n
          """,
          """
          INSERT INTO product
            (product_code, name, description, price_including_tax, photo, photo_description,
             is_active, updated_by, updated_at)
          SELECT 'LOAD-P' || lpad(n::text, 3, '0'), 'LOAD-商品 ' || n, '規模のデータ', 3300,
                 md5('LOAD-' || n), '規模の花束 ' || n, n < 45, 'sato', now()
          FROM generate_series(0, 49) n
          """,
          """
          INSERT INTO product_recipe_line (product_code, line_no, item_code, quantity)
          SELECT 'LOAD-P' || lpad(n::text, 3, '0'), line, 'LOAD-' || lpad(((n * 3 + line) % 100)::text, 3, '0'),
                 line * 2
          FROM generate_series(0, 49) n, generate_series(1, 3) line
          """,
          """
          INSERT INTO staff_member (staff_id, name, password_proof, is_temporary)
          SELECT 'load-' || n, 'LOAD-担当者 ' || n, sato.password_proof, false
          FROM generate_series(1, 9) n, staff_member sato WHERE sato.staff_id = 'sato'
          """,
          // 単品ごとに、1 日 1 回 100 本が入荷した 1 年分。期限の内のものだけに 40 本が残る。
          """
          INSERT INTO stock_lot
            (lot_id, item_code, arrival_date, expiry_date, received_quantity, remaining_quantity,
             origin, purchase_number)
          SELECT 'LOAD-' || item_code || '-' || ago, item_code, :today::date - ago,
                 :today::date - ago + shelf_life_days, 100,
                 CASE WHEN shelf_life_days >= ago THEN 40 ELSE 0 END,
                 'purchase', 'LOAD-H-' || item_code || '-' || ago
          FROM item, generate_series(0, 364) ago
          """,
          """
          INSERT INTO stock_change
            (stock_change_id, lot_id, kind, quantity, quantity_before, quantity_after,
             business_date, recorded_at)
          SELECT lot_id || '-1', lot_id, 'received', 100, 0, 100, arrival_date, now() FROM stock_lot
          UNION ALL
          SELECT lot_id || '-2', lot_id, 'bundled', remaining_quantity - 100, 100,
                 remaining_quantity, arrival_date, now() FROM stock_lot
          """,
          // U3: 直近 50 日の入荷分を、単品ごとに足す。100 本の入荷の後に、廃棄 10、傷み 5、数え違い +2 があり、
          // 残りは 87 本。期限を過ぎたものは、期限が来た入荷分（S3-2）として残る。
          """
          INSERT INTO stock_lot
            (lot_id, item_code, arrival_date, expiry_date, received_quantity, remaining_quantity,
             origin, purchase_number)
          SELECT 'LOAD-D-' || item_code || '-' || ago, item_code, :today::date - ago,
                 :today::date - ago + shelf_life_days, 100, 87,
                 'purchase', 'LOAD-D-H-' || item_code || '-' || ago
          FROM item, generate_series(0, 49) ago
          """,
          """
          INSERT INTO stock_change
            (stock_change_id, lot_id, kind, quantity, quantity_before, quantity_after,
             business_date, staff_id, recorded_at)
          SELECT lot_id || '-1', lot_id, 'received', 100, 0, 100, arrival_date, NULL, now()
            FROM stock_lot WHERE lot_id LIKE 'LOAD-D-%'
          UNION ALL
          SELECT lot_id || '-2', lot_id, 'disposed', -10, 100, 90, arrival_date, 'sato', now()
            FROM stock_lot WHERE lot_id LIKE 'LOAD-D-%'
          UNION ALL
          SELECT lot_id || '-3', lot_id, 'damaged', -5, 90, 85, arrival_date, 'sato', now()
            FROM stock_lot WHERE lot_id LIKE 'LOAD-D-%'
          UNION ALL
          SELECT lot_id || '-4', lot_id, 'miscounted', 2, 85, 87, arrival_date, 'sato', now()
            FROM stock_lot WHERE lot_id LIKE 'LOAD-D-%'
          """,
          // 1 日 100 件の受注に、単品が 3 種類ずつ。過ぎた 275 日と、今日からの 90 日。
          """
          INSERT INTO planned_use (planned_use_id, order_number, item_code, ship_date, quantity)
          SELECT 'LOAD-' || day || '-' || number || '-' || line, 'LOAD-J-' || day || '-' || number,
                 'LOAD-' || lpad(((number * 3 + line + day + 275) % 100)::text, 3, '0'),
                 :today::date + day, 5 + (number + line) % 20
          FROM generate_series(-275, 89) day, generate_series(0, 99) number,
               generate_series(0, 2) line
          """,
          """
          INSERT INTO planned_arrival (purchase_number, item_code, expected_arrival_date, quantity)
          SELECT 'LOAD-Y-' || item_code || '-' || day, item_code, :today::date + day, 100
          FROM item, generate_series(1, 30) day
          """,
          // 今日の朝から、5 分おきに 1 年近くさかのぼる。10 人と 8 種類の操作に分ける。
          """
          INSERT INTO operation_entry
            (entry_id, occurred_at, actor_kind, staff_id, operation_kind, target_kind, target_id,
             content)
          SELECT 'LOAD-' || lpad(n::text, 6, '0'),
                 (:today::date + time '09:00') AT TIME ZONE 'Asia/Tokyo' - n * interval '5 minutes',
                 'staff', CASE WHEN n % 10 = 0 THEN 'sato' ELSE 'load-' || n % 10 END,
                 (ARRAY['item.changed', 'item.registered', 'item.stopped', 'item.resumed',
                        'product.changed', 'product.stopped', 'staff.registered',
                        'staff.stopped'])[n / 10 % 8 + 1],
                 (ARRAY['item', 'item', 'item', 'item', 'product', 'product', 'staff', 'staff'])
                   [n / 10 % 8 + 1],
                 'LOAD-001', '規模のデータ'
          FROM generate_series((SELECT count(*) FROM operation_entry) + 1, 100000) n
          """);

  /** U4: 発注 1 年分（単品 100 種 × 365 日）。入荷済みと取り消しだけで、入荷待ちと未入荷は別に足す。 */
  static final int PURCHASE_HISTORY = 36_500;

  private static final String PURCHASE_HISTORY_SQL =
      """
      INSERT INTO purchase_order
        (purchase_number, item_code, supplier_id, supplier_name, supplier_contact, purchase_unit,
         required_quantity, ordered_quantity, ordered_date, expected_arrival_date, status,
         received_date, received_quantity, lot_id, version, created_by, updated_by, updated_at)
      SELECT 'P' || lpad(row_number() OVER (ORDER BY ago DESC, item.item_code)::text, 6, '0'),
             item.item_code, supplier.supplier_id, supplier.name, supplier.contact, 100,
             90, 100, :today::date - ago - 2, :today::date - ago,
             CASE WHEN ago % 20 = 7 THEN 'cancelled' ELSE 'received' END,
             CASE WHEN ago % 20 = 7 THEN NULL ELSE :today::date - ago END,
             CASE WHEN ago % 20 = 7 THEN NULL ELSE 100 END,
             CASE WHEN ago % 20 = 7 THEN NULL ELSE 'LOAD-' || item.item_code || '-' || ago END,
             1, 'sato', 'sato', now()
      FROM item JOIN supplier USING (supplier_id), generate_series(0, 364) ago
      """;

  /** U4: 入荷待ちと未入荷の発注を count 件足す（入荷予定も同じ番号で置く）。4 件に 1 件が未入荷。 すでにある番号の続きから数え、数え場所を最後の番号に合わせる。 */
  static void addOpenOrders(JdbcClient owner, LocalDate today, int count) {
    var start =
        owner
            .sql("SELECT coalesce(max(substr(purchase_number, 2)::int), 0) FROM purchase_order")
            .query(Integer.class)
            .single();
    owner
        .sql(
            """
            INSERT INTO purchase_order
              (purchase_number, item_code, supplier_id, supplier_name, supplier_contact,
               purchase_unit, required_quantity, ordered_quantity, ordered_date,
               expected_arrival_date, status, version, created_by, updated_by, updated_at)
            SELECT 'P' || lpad((:start + n)::text, 6, '0'), item.item_code, supplier.supplier_id,
                   supplier.name, supplier.contact, 100, 90, 100,
                   :today::date - (n % 3) - 4,
                   CASE WHEN n % 4 = 0 THEN :today::date - 1 - n % 5
                        ELSE :today::date + 1 + n % 10 END,
                   'pending', 1, 'sato', 'sato', now()
            FROM generate_series(1, :count) n
            JOIN item ON item.item_code = 'LOAD-' || lpad((n % 90)::text, 3, '0')
            JOIN supplier USING (supplier_id)
            """)
        .param("start", start)
        .param("today", today.toString())
        .param("count", count)
        .update();
    owner
        .sql(
            """
            INSERT INTO planned_arrival (purchase_number, item_code, expected_arrival_date, quantity)
            SELECT purchase_number, item_code, expected_arrival_date, ordered_quantity
              FROM purchase_order WHERE status = 'pending'
               AND purchase_number NOT IN (SELECT purchase_number FROM planned_arrival)
            """)
        .update();
    owner
        .sql("UPDATE purchase_number_counter SET last_number = :last")
        .param("last", start + count)
        .update();
    owner.sql("ANALYZE").update();
  }

  /** U4: 発注 1 年分を入れ、続けて入荷待ちと未入荷を openOrders 件足す。{@link #insert} の後に呼ぶ。 */
  static void insertPurchases(JdbcClient owner, LocalDate today, int openOrders) {
    owner.sql(PURCHASE_HISTORY_SQL).param("today", today.toString()).update();
    var actual = owner.sql("SELECT count(*) FROM purchase_order").query(Integer.class).single();
    if (actual != PURCHASE_HISTORY) {
      throw new IllegalStateException(
          "発注の件数が予定と違います: %d件（予定 %d件）".formatted(actual, PURCHASE_HISTORY));
    }
    addOpenOrders(owner, today, openOrders);
  }

  private ScaleData() {}

  /** 最初の管理者（{@link Staff#SATO}）を作った後の、測るための保存場所に入れる。 */
  static void insert(JdbcClient owner, LocalDate today) {
    for (var statement : STATEMENTS) {
      var spec = owner.sql(statement);
      (statement.contains(":today") ? spec.param("today", today.toString()) : spec).update();
    }
    owner.sql("ANALYZE").update();
    COUNTS.forEach((table, expected) -> {
      var actual = owner.sql("SELECT count(*) FROM " + table).query(Integer.class).single();
      if (!actual.equals(expected)) {
        throw new IllegalStateException(
            "%s の件数が予定と違います: %d件（予定 %d件）".formatted(table, actual, expected));
      }
    });
  }
}
