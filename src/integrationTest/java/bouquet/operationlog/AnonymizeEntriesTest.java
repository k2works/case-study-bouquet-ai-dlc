package bouquet.operationlog;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u8")
@DisplayName("操作の記録の個人情報を消す入口（K3 の anonymizeEntries。BR45.2、BR46.3）")
class AnonymizeEntriesTest {
  private static final String CUSTOMER = "b71c0000000000000000000000000001";

  private static TestDatabase database;
  private static TestApp app;
  private static OperationLog log;

  @BeforeAll
  static void start() {
    database = TestDatabase.migrated();
    app = TestApp.withoutWeb(database.app(), new TestClock("2026-04-01T00:00:00Z"));
    log = app.get(OperationLog.class);
  }

  @AfterAll
  static void stop() {
    app.close();
  }

  @BeforeEach
  void clear() {
    database.asOwner().sql("DELETE FROM operation_entry").update();
  }

  private void entry(String id, String orderNumber, String customerId, String personal) {
    database
        .asOwner()
        .sql(
            "INSERT INTO operation_entry (entry_id, occurred_at, actor_kind, staff_id,"
                + " operation_kind, target_kind, target_id, order_number, customer_id, content,"
                + " personal_content) VALUES (:id, '2026-03-01T00:00:00Z', 'system', NULL,"
                + " 'order.cancelled', '受注', :target, :order, :customer, '取り消した', :personal)")
        .param("id", id)
        .param("target", orderNumber == null ? "x" : orderNumber)
        .param("order", orderNumber)
        .param("customer", customerId)
        .param("personal", personal)
        .update();
  }

  private int erased() {
    return database
        .asOwner()
        .sql(
            "SELECT count(*) FROM operation_entry WHERE personal_content IS NULL"
                + " AND anonymized_at IS NOT NULL")
        .query(Integer.class)
        .single();
  }

  @Test
  @DisplayName("注文番号で選んだ記録の個人情報だけを空にし、消した日時を入れる。ほかの列は変えない")
  void erasesByOrderNumber() {
    entry("E1", "O000001", null, "届け先 花子");
    entry("E2", "O000002", null, "届け先 太郎");
    entry("E3", null, null, "個人情報");

    var count = log.anonymizeEntries(List.of("O000001"), null);

    assertThat(count).isEqualTo(1);
    assertThat(erased()).isEqualTo(1);
    assertThat(
            database
                .asOwner()
                .sql(
                    "SELECT count(*) FROM operation_entry WHERE entry_id = 'E1'"
                        + " AND content = '取り消した' AND operation_kind = 'order.cancelled'"
                        + " AND actor_kind = 'system' AND target_id = 'O000001'")
                .query(Integer.class)
                .single())
        .isEqualTo(1);
  }

  @Test
  @DisplayName("得意先の番号でも選べ、注文番号と合わせて 1 回で消せる。前に消した番号を渡しても壊れず、日時は変わらない")
  void erasesByCustomerAndIsIdempotent() {
    entry("E1", "O000001", CUSTOMER, "個人");
    entry("E2", null, CUSTOMER, "個人");
    entry("E3", "O000003", null, "個人");
    entry("E4", "O000004", null, "個人");

    var first = log.anonymizeEntries(List.of("O000003"), CUSTOMER);
    var firstAt =
        database
            .asOwner()
            .sql("SELECT max(anonymized_at)::text FROM operation_entry")
            .query(String.class)
            .single();
    var second = log.anonymizeEntries(List.of("O000003", "O000001"), CUSTOMER);

    assertThat(first).isEqualTo(3);
    assertThat(second).isZero();
    assertThat(erased()).isEqualTo(3);
    assertThat(
            database
                .asOwner()
                .sql("SELECT max(anonymized_at)::text FROM operation_entry")
                .query(String.class)
                .single())
        .isEqualTo(firstAt);
  }

  @Test
  @DisplayName("何も渡さなければ何も消さない。個人情報がない記録は数えない")
  void nothingToErase() {
    entry("E1", "O000001", null, null);

    assertThat(log.anonymizeEntries(List.of(), null)).isZero();
    assertThat(log.anonymizeEntries(List.of("O000001"), null)).isZero();
    assertThat(erased()).isZero();
  }

  @Test
  @DisplayName("多くの注文番号（1,000 件）を渡しても動く")
  void manyOrderNumbers() {
    entry("E1", "O000999", null, "個人");
    var numbers = new java.util.ArrayList<String>();
    for (var i = 1; i <= 1000; i++) {
      numbers.add("O%06d".formatted(i));
    }

    assertThat(log.anonymizeEntries(numbers, null)).isEqualTo(1);
  }
}
