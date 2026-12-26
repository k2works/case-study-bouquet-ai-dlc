package bouquet.ordering;

import bouquet.shared.Actor;
import bouquet.testing.Fixtures;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.jdbc.core.simple.JdbcClient;

/** 受注の統合テストが共通で使う前提。時計は 2026-04-01（日本時間の 9 時台）。 */
final class OrderCase {
  static final String START = "2026-04-01T00:15:00Z";
  static final LocalDate TODAY = LocalDate.parse("2026-04-01");

  /** 最初の届け日（今日 + 2 日）。出荷日は今日 + 1 日。 */
  static final LocalDate DELIVERY = LocalDate.parse("2026-04-03");

  private static final AtomicInteger SEQUENCE = new AtomicInteger();

  final TestDatabase database;
  final TestClock clock;
  final TestApp app;

  OrderCase(TestDatabase database, String... properties) {
    this.database = database;
    this.clock = new TestClock(START);
    this.app = TestApp.withoutWeb(database.app(), clock, properties);
  }

  /** 問い合わせの名前を queries に書き留める版。 */
  OrderCase(TestDatabase database, java.util.List<String> queries) {
    this.database = database;
    this.clock = new TestClock(START);
    this.app = TestApp.recordingQueries(database.app(), clock, queries);
  }

  JdbcClient owner() {
    return database.asOwner();
  }

  /** 基本情報、在庫、受注を、すべて消す。 */
  void clear() {
    clock.set(START);
    Fixtures.clearBusinessData(owner());
    owner().sql("DELETE FROM staff_member").update();
  }

  /** 単品を作り、今日入荷した在庫を quantity 本入れる。 */
  void item(String itemCode, int quantity) {
    Fixtures.item(owner(), itemCode, 5);
    owner()
        .sql(
            """
            INSERT INTO stock_lot (lot_id, item_code, arrival_date, expiry_date, received_quantity,
                remaining_quantity, origin, purchase_number)
              VALUES (:lot, :item, '2026-04-01', '2026-04-06', :quantity, :quantity, 'initial', NULL)
            """)
        .param("lot", "L-" + itemCode)
        .param("item", itemCode)
        .param("quantity", quantity)
        .update();
  }

  /** 構成の単品を 1 本ずつ使う商品。 */
  void product(String productCode, String... itemCodes) {
    Fixtures.product(owner(), productCode, itemCodes);
  }

  /** 使える得意先を 1 人作り、その Actor を返す（パスワードは決めない）。 */
  Actor customer() {
    var id =
        HexFormat.of()
            .formatHex(
                java.nio.ByteBuffer.allocate(16)
                    .putLong(0)
                    .putLong(SEQUENCE.incrementAndGet())
                    .array());
    owner()
        .sql(
            "INSERT INTO customer (customer_id, name, email, password_proof, created_at)"
                + " VALUES (:id, :name, :email, 'なし', now())")
        .param("id", id)
        .param("name", "得意先 " + id.substring(24))
        .param("email", id + "@example.com")
        .update();
    return Actor.customer(id);
  }

  static OrderRequest request(String key, String productCode, LocalDate delivery) {
    return new OrderRequest(
        key, productCode, delivery, "届け先 花子", "東京都千代田区 1-1", "03-1234-5678", "贈り主 太郎", "おめでとう");
  }

  int count(String sql) {
    return owner().sql(sql).query(Integer.class).single();
  }

  void close() {
    app.close();
  }
}
