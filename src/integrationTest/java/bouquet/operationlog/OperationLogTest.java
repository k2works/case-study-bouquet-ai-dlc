package bouquet.operationlog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bouquet.accounts.Accounts;
import bouquet.shared.Actor;
import bouquet.shared.Result;
import bouquet.shared.Secret;
import bouquet.shared.database.Transactions;
import bouquet.testing.LoggedOperation;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u1")
@DisplayName("操作の記録（US9.1、BR7、BR1.7）")
class OperationLogTest {
  private static final Actor STAFF = Actor.staff("sato", true);
  private static final Actor COMMAND = Actor.system("create-admin");

  private static TestDatabase database;
  private static TestApp app;
  private static OperationLog log;
  private static Transactions transactions;
  private static Accounts accounts;

  @BeforeAll
  static void start() {
    database = TestDatabase.migrated();
    app = TestApp.withoutWeb(database.app(), new TestClock("2026-04-01T00:00:00Z"));
    log = app.get(OperationLog.class);
    transactions = app.get(Transactions.class);
    accounts = app.get(Accounts.class);
  }

  @AfterAll
  static void stop() {
    app.close();
  }

  @BeforeEach
  void clear() {
    database
        .asOwner()
        .sql("DELETE FROM operation_entry; DELETE FROM login_session; DELETE FROM staff_member")
        .update();
  }

  @Test
  @DisplayName("担当者か仕組みか、対象、内容を、足した順に並ぶように残す")
  void appendsInOrder() {
    transactions.runInOneTransaction(
        STAFF,
        () -> {
          IntStream.range(0, 20).forEach(i -> log.appendEntry(STAFF, entry("N" + i)));
          log.appendEntry(COMMAND, entry("LAST"));
          return Result.done("できた");
        });

    var entries = LoggedOperation.readAll(database.asOwner());
    assertThat(entries).hasSize(21);
    assertThat(entries.getFirst())
        .isEqualTo(new LoggedOperation("staff", "sato", "test", "N0", "内容"));
    assertThat(entries.getLast())
        .isEqualTo(new LoggedOperation("system", null, "test", "LAST", "内容"));
    assertThat(entries.subList(0, 20))
        .extracting(LoggedOperation::targetId)
        .containsExactlyElementsOf(IntStream.range(0, 20).mapToObj(i -> "N" + i).toList());
  }

  @Test
  @DisplayName("変更と同じまとまりの中だけで足せる。まとまりが失敗したら、記録も残らない")
  void belongsToTransaction() {
    assertThatThrownBy(() -> log.appendEntry(STAFF, entry("N1")))
        .isInstanceOf(IllegalStateException.class);

    transactions.runInOneTransaction(
        STAFF,
        () -> {
          log.appendEntry(STAFF, entry("N2"));
          return Result.refused("not-found");
        });

    assertThat(LoggedOperation.readAll(database.asOwner())).isEmpty();
  }

  @Test
  @DisplayName("管理者を作る、出し直す、決めることを残す。ログインは残さず、パスワードと氏名も入れない")
  void recordsAccountOperations() {
    var first = accounts.createFirstAdmin(COMMAND, "sato", "佐藤 花子").value().password();
    accounts.logIn("sato", first);
    accounts.logIn("sato", new Secret("chigau-password"));
    var own = new Secret("春の 花束を つくる花屋");
    accounts.changePassword(STAFF, own);
    var second =
        accounts
            .reissueAdminPassword(Actor.system("reset-admin-password"), "sato")
            .value()
            .password();

    var entries = LoggedOperation.readAll(database.asOwner());
    assertThat(entries)
        .containsExactly(
            new LoggedOperation("system", null, "admin.created", "sato", "最初の管理者を作った"),
            new LoggedOperation("staff", "sato", "password.decided", "sato", "パスワードを決めた"),
            new LoggedOperation(
                "system", null, "temporary-password.issued", "sato", "仮のパスワードを出し直した"));
    var everything =
        database
            .asOwner()
            .sql("SELECT operation_entry::text FROM operation_entry")
            .query()
            .listOfRows()
            .toString();
    assertThat(everything)
        .doesNotContain(first.reveal(), own.reveal(), second.reveal(), "花子", "argon2");
  }

  @Test
  @DisplayName("記録を残せなければ、パスワードも変わらない")
  void changesNothingWithoutEntry() {
    var temporary = accounts.createFirstAdmin(COMMAND, "sato", "佐藤 花子").value().password();
    database.asOwner().sql("REVOKE INSERT ON operation_entry FROM bouquet_app").update();
    try {
      assertThatThrownBy(() -> accounts.changePassword(STAFF, new Secret("春の 花束を つくる花屋")))
          .isInstanceOf(org.springframework.dao.DataAccessException.class);
    } finally {
      database.asOwner().sql("GRANT INSERT ON operation_entry TO bouquet_app").update();
    }

    assertThat(accounts.logIn("sato", temporary).value().mustChangePassword()).isTrue();
  }

  private static NewEntry entry(String targetId) {
    return NewEntry.of("test", "item", targetId, "内容");
  }
}
