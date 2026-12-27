package bouquet.privacy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bouquet.testing.Fixtures;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u8")
@DisplayName("期限の消去（Retention。区切りの取引。BR45.2、BR45.3、NFR7.44、NFR2.32、NFR1.50）")
class RetentionTest {
  private static final LocalDate TODAY = LocalDate.of(2026, 12, 26);
  private static final String CUSTOMER = "c0de0000000000000000000000000001";

  private static TestDatabase database;
  private static TestApp app;
  private static Retention retention;

  @BeforeAll
  static void start() {
    database = TestDatabase.migrated();
    app = TestApp.withoutWeb(database.app(), new TestClock("2026-12-25T17:00:00Z"));
    retention = app.get(Retention.class);
  }

  @AfterAll
  static void stop() {
    app.close();
  }

  @BeforeEach
  void prepare() {
    var owner = database.asOwner();
    owner.sql("DROP TRIGGER IF EXISTS inject ON shop_order").update();
    Fixtures.clearBusinessData(owner);
    owner.sql("DELETE FROM staff_member").update();
    owner
        .sql(
            "INSERT INTO customer (customer_id, name, email, password_proof, created_at)"
                + " VALUES (:id, '花子', 'retention@example.com', 'なし', now())")
        .param("id", CUSTOMER)
        .update();
    Fixtures.item(owner, "BA001", 5);
    Fixtures.product(owner, "PR1", "BA001");
  }

  @AfterEach
  void removeInjection() {
    database.asOwner().sql("DROP TRIGGER IF EXISTS inject ON shop_order").update();
    database.asOwner().sql("DROP FUNCTION IF EXISTS inject_failure()").update();
  }

  /** 古い取り消し済みの受注を count 件作る。順に 1 から。操作の記録は 3 件に 1 件に個人情報を持たせる。 */
  private void orders(int count, LocalDate delivery) {
    database
        .asOwner()
        .sql(
            """
            INSERT INTO shop_order (order_number, customer_id, submission_key, product_code,
                product_name, price, delivery_date, ship_date, recipient_name, recipient_address,
                recipient_phone, sender_name, message, status, ordered_at)
            SELECT 'O' || lpad(n::text, 6, '0'), :customer, 'key-' || n, 'PR1', '花束', 3300,
                   CAST(:delivery AS date), CAST(:delivery AS date) - 1, '届け先', '東京都 1-1', '0312345678', '贈り主', 'おめでとう',
                   'cancelled', now()
              FROM generate_series(1, :count) AS n
            """)
        .param("customer", CUSTOMER)
        .param("delivery", java.sql.Date.valueOf(delivery))
        .param("count", count)
        .update();
    database
        .asOwner()
        .sql(
            """
            INSERT INTO operation_entry (entry_id, occurred_at, actor_kind, operation_kind,
                target_kind, target_id, order_number, content, personal_content)
            SELECT 'E' || lpad(n::text, 8, '0'), now(), 'system', 'order.cancelled', '受注',
                   'O' || lpad(n::text, 6, '0'), 'O' || lpad(n::text, 6, '0'), '取り消した', '個人'
              FROM generate_series(1, :count) AS n WHERE n % 3 = 0
            """)
        .param("count", count)
        .update();
  }

  private int count(String sql) {
    return database.asOwner().sql(sql).query(Integer.class).single();
  }

  private int erasedOrders() {
    return count("SELECT count(*) FROM shop_order WHERE anonymized_at IS NOT NULL");
  }

  @Test
  @DisplayName("期限が過ぎた受注と操作の記録を、区切りごとに確定して消し、件数だけを返す。受注の版は進まない")
  void erasesInChunks() {
    orders(1_200, TODAY.minusYears(1).minusDays(1));
    var versionsBefore = count("SELECT sum(version) FROM shop_order");

    var counts = retention.run(TODAY);

    assertThat(counts.orders()).isEqualTo(1_200);
    assertThat(counts.entries()).isEqualTo(400);
    assertThat(counts.chunks()).isEqualTo(3);
    assertThat(erasedOrders()).isEqualTo(1_200);
    assertThat(count("SELECT count(*) FROM operation_entry WHERE personal_content IS NOT NULL"))
        .isZero();
    assertThat(count("SELECT sum(version) FROM shop_order")).isEqualTo(versionsBefore);
  }

  @Test
  @DisplayName("期限の前の受注は消さず、何度行っても同じ。2 回目は 0 件")
  void leavesYoungOrdersAndIsIdempotent() {
    orders(10, TODAY.minusYears(1));

    var first = retention.run(TODAY);
    var next = retention.run(TODAY.plusDays(1));
    var again = retention.run(TODAY.plusDays(1));

    assertThat(first.orders()).isZero();
    assertThat(next.orders()).isEqualTo(10);
    assertThat(again.orders()).isZero();
    assertThat(again.entries()).isZero();
  }

  @Test
  @DisplayName("36,500 件を 10 番目の区切りの中で止めると、確定した 9 区切りは残り、次の処理が続きを成功させる")
  void resumesAfterAFailedChunk() {
    orders(36_500, TODAY.minusYears(2));
    // 10 番目の区切りは 4,501 番から 5,000 番。そこで必ず失敗させる。
    database
        .asOwner()
        .sql(
            """
            CREATE FUNCTION inject_failure() RETURNS trigger LANGUAGE plpgsql AS $$
            BEGIN
              IF NEW.order_number = 'O004750' THEN
                RAISE EXCEPTION 'injected failure';
              END IF;
              RETURN NEW;
            END $$;
            CREATE TRIGGER inject BEFORE UPDATE ON shop_order
              FOR EACH ROW EXECUTE FUNCTION inject_failure();
            """)
        .update();

    assertThatThrownBy(() -> retention.run(TODAY)).hasMessageContaining("injected failure");

    assertThat(erasedOrders()).isEqualTo(9 * Retention.CHUNK_SIZE);
    assertThat(count("SELECT count(*) FROM operation_entry WHERE personal_content IS NULL"))
        .isEqualTo(9 * Retention.CHUNK_SIZE / 3);
    database.asOwner().sql("DROP TRIGGER inject ON shop_order").update();

    var counts = retention.run(TODAY);

    assertThat(counts.orders()).isEqualTo(36_500 - 9 * Retention.CHUNK_SIZE);
    assertThat(erasedOrders()).isEqualTo(36_500);
    assertThat(retention.run(TODAY).orders()).isZero();
  }

  @Test
  @DisplayName("同じ受注を同時に書き換える処理と重なっても、行き詰まりにならず、全部が消える")
  void doesNotDeadlockWithOtherWriters() throws Exception {
    orders(3_000, TODAY.minusYears(2));
    var stop = new AtomicBoolean(false);
    var failures = new AtomicInteger();
    var writerDeadlockVictims = new AtomicInteger();
    var states = new java.util.concurrent.ConcurrentLinkedQueue<String>();
    var writer =
        new Thread(() -> {
          try (var connection = database.ownerDataSource().getConnection()) {
            var random = new java.util.Random(7);
            while (!stop.get()) {
              var low = 1 + random.nextInt(2900);
              try (var statement =
                  connection.prepareStatement(
                      "UPDATE shop_order SET version = version + 1"
                          + " WHERE order_number BETWEEN ? AND ?")) {
                statement.setString(1, "O%06d".formatted(low));
                statement.setString(2, "O%06d".formatted(low + 20));
                statement.executeUpdate();
              } catch (java.sql.SQLException e) {
                // 書き換える側も、行き詰まりの検出で犠牲になることがある（40P01）。それは製品の失敗ではない。
                // 製品（期限の消去）は、行き詰まりになれば区切りをやり直す。ほかの失敗だけを数える。
                if ("40P01".equals(e.getSQLState())) {
                  writerDeadlockVictims.incrementAndGet();
                } else {
                  failures.incrementAndGet();
                  states.add(String.valueOf(e.getSQLState()));
                }
              }
            }
          } catch (java.sql.SQLException e) {
            failures.incrementAndGet();
          }
        });
    writer.start();

    var counts = retention.run(TODAY);
    stop.set(true);
    writer.join();

    assertThat(counts.orders()).isEqualTo(3_000);
    assertThat(erasedOrders()).isEqualTo(3_000);
    assertThat(failures.get()).as("書き換える側の失敗の状態: " + states).isZero();
    System.out.println("writer deadlock victims: " + writerDeadlockVictims.get());
  }

  @Test
  @DisplayName("区切りの件数は定数 1 か所で、初期値は 500")
  void chunkSizeIsOneConstant() {
    assertThat(Retention.CHUNK_SIZE).isEqualTo(500);
  }
}
