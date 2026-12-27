package bouquet.privacy;

import bouquet.shared.Actor;
import bouquet.testing.Fixtures;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.jdbc.core.simple.JdbcClient;

/** U8 のつないだテストが使う、アプリと表と求めの記録の置き場所。 */
final class PrivacyCase implements AutoCloseable {
  /** 今日は 2026-12-26（日本時間）。 */
  static final LocalDate TODAY = LocalDate.of(2026, 12, 26);

  static final String NOW = "2026-12-25T17:00:00Z";
  static final Actor STAFF = Actor.staff("staff01", false);

  private static final AtomicLong SEQUENCE = new AtomicLong();

  final TestDatabase database;
  final LedgerFaults faults = new LedgerFaults();
  final Path ledgerDirectory;
  final TestApp app;

  PrivacyCase() {
    database = TestDatabase.migrated();
    try {
      ledgerDirectory = LedgerFaults.scratch();
    } catch (IOException e) {
      throw new IllegalStateException(e);
    }
    app =
        TestApp.withoutWeb(
            database.app(),
            new TestClock(NOW),
            target ->
                target.registerBean(
                    "ledgerFaults",
                    LedgerIo.class,
                    () -> faults,
                    definition -> definition.setPrimary(true)),
            "bouquet.ledger.directory=" + ledgerDirectory,
            "bouquet.backup.directory=" + backupDirectory());
  }

  /** 控えの置き場所（テストの作業場所の中。この PC の backups/ には触れない）。 */
  Path backupDirectory() {
    return ledgerDirectory.resolveSibling(ledgerDirectory.getFileName() + "-backups");
  }

  JdbcClient owner() {
    return database.asOwner();
  }

  /** 表を空にし、基本の材料と担当者を入れ直す。 */
  void clear() {
    faults.clear();
    clearLedger();
    owner().sql("DROP TRIGGER IF EXISTS inject ON shop_order").update();
    Fixtures.clearBusinessData(owner());
    owner().sql("DELETE FROM staff_member").update();
    Fixtures.staff(owner(), "staff01", "担当 一郎", false);
    Fixtures.item(owner(), "BA001", 5);
    Fixtures.product(owner(), "PR1", "BA001");
  }

  /** 求めの記録を空にする（テストの作業場所の中だけ）。 */
  void clearLedger() {
    try (var files = java.nio.file.Files.walk(ledgerDirectory)) {
      for (var path : files.sorted(java.util.Comparator.reverseOrder()).toList()) {
        if (!path.equals(ledgerDirectory)) {
          java.nio.file.Files.delete(path);
        }
      }
    } catch (IOException e) {
      throw new IllegalStateException(e);
    }
  }

  /** 使える得意先を 1 人作り、番号を返す。 */
  String customer() {
    var id =
        HexFormat.of()
            .formatHex(
                java.nio.ByteBuffer.allocate(16)
                    .putLong(0x5eed)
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
    return id;
  }

  /** 個人情報の 5 つを持つ受注を 1 件。 */
  void order(String number, String owner, String status, LocalDate delivery) {
    owner()
        .sql(
            """
            INSERT INTO shop_order (order_number, customer_id, submission_key, product_code,
                product_name, price, delivery_date, ship_date, recipient_name, recipient_address,
                recipient_phone, sender_name, message, status, ordered_at, shipped_on,
                could_not_ship_on, version)
            VALUES (:number, :owner, :key, 'PR1', '花束', 3300, :delivery, :ship, '届け先 花子',
                '東京都 1-1', '0312345678', '贈り主 太郎', 'おめでとう', :status, now(),
                CASE WHEN :status = 'shipped' THEN CAST(:delivery AS date) END,
                CASE WHEN :status = 'could-not-ship' THEN CAST(:delivery AS date) + 1 END, 3)
            """)
        .param("number", number)
        .param("owner", owner)
        .param("key", "key-" + number)
        .param("delivery", java.sql.Date.valueOf(delivery))
        .param("ship", java.sql.Date.valueOf(delivery.minusDays(1)))
        .param("status", status)
        .update();
  }

  /** その受注に個人情報を持つ操作の記録を 1 件。 */
  void entry(String entryId, String orderNumber, String customerId) {
    owner()
        .sql(
            """
            INSERT INTO operation_entry (entry_id, occurred_at, actor_kind, operation_kind,
                target_kind, target_id, order_number, customer_id, content, personal_content)
            VALUES (:id, now(), 'system', 'order.cancelled', '受注', :number, :number, :customer,
                '取り消した', '個人 情報')
            """)
        .param("id", entryId)
        .param("number", orderNumber)
        .param("customer", customerId)
        .update();
  }

  void draft(String customerId) {
    owner()
        .sql(
            "INSERT INTO order_draft (customer_id, recipient_name, recipient_address, updated_at)"
                + " VALUES (:id, '下書き 花子', '東京都 2-2', now())")
        .param("id", customerId)
        .update();
  }

  void session(String customerId) {
    owner()
        .sql(
            "INSERT INTO customer_session (session_hash, customer_id, started_at, last_used_at)"
                + " VALUES (:hash, :id, now(), now())")
        .param("hash", "%064x".formatted(SEQUENCE.incrementAndGet()))
        .param("id", customerId)
        .update();
  }

  int count(String sql) {
    return owner().sql(sql).query(Integer.class).single();
  }

  /** 後始末の確かめ（LeakCheck）。門と順番待ちが空で、アプリの接続が使われていない。 */
  void assertNoLeak() {
    var gate = app.get(ErasureGate.class);
    var queue = app.get(ErasureQueue.class);
    org.assertj.core.api.Assertions.assertThat(gate.inUse()).as("求めの門の使用中").isZero();
    org.assertj.core.api.Assertions.assertThat(queue.inUse()).as("順番待ちの行列").isZero();
    org.assertj.core.api.Assertions.assertThat(
            count(
                "SELECT count(*) FROM pg_stat_activity WHERE datname = current_database()"
                    + " AND usename = 'bouquet_app' AND state IN ('active', 'idle in transaction')"))
        .as("使われている接続")
        .isZero();
  }

  @Override
  public void close() {
    app.close();
  }
}
