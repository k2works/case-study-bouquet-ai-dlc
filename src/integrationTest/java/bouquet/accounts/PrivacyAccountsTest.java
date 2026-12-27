package bouquet.accounts;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.shared.Actor;
import bouquet.shared.Refusal;
import bouquet.shared.Secret;
import bouquet.shared.ServiceFlag;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import java.time.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u8")
@DisplayName("得意先の停止、再開、消去と、休止（BR46.3、BR46.4、BR48.1、BR48.3）")
class PrivacyAccountsTest {
  private static final Secret OWN = new Secret("春の花束を つくる花屋さん");
  private static final String START = "2026-04-01T00:00:00Z";

  private static TestDatabase database;
  private static TestApp app;
  private static CustomerAccounts customers;
  private static Accounts accounts;
  private static ServiceFlag flag;

  @BeforeAll
  static void start() {
    database = TestDatabase.migrated();
    app = TestApp.withoutWeb(database.app(), new TestClock(START));
    customers = app.get(CustomerAccounts.class);
    accounts = app.get(Accounts.class);
    flag = app.get(ServiceFlag.class);
  }

  @AfterAll
  static void stop() {
    app.close();
  }

  @BeforeEach
  void clear() {
    database
        .asOwner()
        .sql(
            "DELETE FROM customer_session; DELETE FROM customer_login_attempt;"
                + " DELETE FROM order_draft; DELETE FROM customer; DELETE FROM login_session;"
                + " DELETE FROM staff_member; DELETE FROM operation_entry;"
                + " UPDATE service_state SET is_suspended = false, reason = NULL")
        .update();
    flag.clear();
  }

  @AfterEach
  void clearFlag() {
    flag.clear();
  }

  private String register(String email) {
    var grant = customers.register("山田 花子", email, OWN).value();
    return customers.identifyCustomer(grant.sessionToken()).value().actor().id();
  }

  private int count(String sql) {
    return database.asOwner().sql(sql).query(Integer.class).single();
  }

  // ---- 得意先の停止と再開 ----

  @Test
  @DisplayName("停止すると、ログインの状態を終え、以後のログインと確かめと押さえを断る。同じ呼び出しを何度行っても同じ")
  void suspendsACustomer() {
    var grant = customers.register("山田 花子", "hanako@example.com", OWN).value();
    var id = customers.identifyCustomer(grant.sessionToken()).value().actor().id();

    var first = customers.suspendCustomer(id);
    var second = customers.suspendCustomer(id);

    assertThat(first.isDone()).isTrue();
    assertThat(first.value()).isEqualTo(1);
    assertThat(second.isDone()).isTrue();
    assertThat(second.value()).isZero();
    assertThat(customers.identifyCustomer(grant.sessionToken()).refusal().reason())
        .isIn(Accounts.NOT_LOGGED_IN, Accounts.ACCOUNT_STOPPED);
    assertThat(customers.logIn("hanako@example.com", OWN).refusal().reason())
        .isEqualTo(Accounts.LOGIN_FAILED);
    assertThat(count("SELECT count(*) FROM customer_session")).isZero();
  }

  @Test
  @DisplayName("ない番号は not-found、消した得意先は already-erased で断る")
  void unknownAndErasedCustomers() {
    var id = register("a@example.com");
    customers.anonymizeCustomer(id);

    assertThat(customers.suspendCustomer("0".repeat(32)).refusal().reason())
        .isEqualTo(Refusal.NOT_FOUND);
    assertThat(customers.suspendCustomer(id).refusal().reason())
        .isEqualTo(CustomerAccounts.ALREADY_ERASED);
    assertThat(customers.resumeCustomer(id).refusal().reason())
        .isEqualTo(CustomerAccounts.ALREADY_ERASED);
    assertThat(customers.suspendCustomer("not-an-id").refusal().reason())
        .isEqualTo(Refusal.NOT_FOUND);
  }

  @Test
  @DisplayName("確定の途中（得意先の行の押さえ）が 10 秒までに終わらなければ suspend-timeout で断り、得意先は使えるまま")
  void suspendTimesOutWhileConfirmationHoldsTheRow() throws Exception {
    var id = register("b@example.com");
    try (var connection = database.ownerDataSource().getConnection()) {
      connection.setAutoCommit(false);
      try (var statement =
          connection.prepareStatement("SELECT * FROM customer WHERE customer_id = ? FOR UPDATE")) {
        statement.setString(1, id);
        statement.executeQuery();
        var started = System.nanoTime();

        var result = customers.suspendCustomer(id);

        var waited = Duration.ofNanos(System.nanoTime() - started);
        assertThat(result.refusal().reason()).isEqualTo(CustomerAccounts.SUSPEND_TIMEOUT);
        assertThat(waited).isBetween(Duration.ofSeconds(9), Duration.ofSeconds(14));
      } finally {
        connection.rollback();
      }
    }
    assertThat(count("SELECT count(*) FROM customer WHERE is_active")).isEqualTo(1);
  }

  @Test
  @DisplayName("確定が先に終われば待たずに停止できる")
  void suspendsAfterTheHolderCommits() throws Exception {
    var id = register("c@example.com");
    try (var connection = database.ownerDataSource().getConnection()) {
      connection.setAutoCommit(false);
      try (var statement =
          connection.prepareStatement("SELECT * FROM customer WHERE customer_id = ? FOR UPDATE")) {
        statement.setString(1, id);
        statement.executeQuery();
        var release =
            new Thread(() -> {
              try {
                Thread.sleep(1500);
                connection.commit();
              } catch (Exception e) {
                throw new IllegalStateException(e);
              }
            });
        release.start();

        var result = customers.suspendCustomer(id);

        release.join();
        assertThat(result.isDone()).isTrue();
      }
    }
    assertThat(count("SELECT count(*) FROM customer WHERE is_active")).isZero();
  }

  @Test
  @DisplayName("再開すると使える状態に戻り、版が 1 進む。すでに使えるなら何も変えない")
  void resumesACustomer() {
    var id = register("d@example.com");
    customers.suspendCustomer(id);
    var before = customers.getCustomers(Actor.staff("sato", false), java.util.List.of(id)).value();

    var resumed = customers.resumeCustomer(id);
    var again = customers.resumeCustomer(id);

    assertThat(resumed.value().isActive()).isTrue();
    assertThat(resumed.value().version()).isEqualTo(before.getFirst().version() + 1);
    assertThat(again.value().version()).isEqualTo(resumed.value().version());
    assertThat(customers.logIn("d@example.com", OWN).isDone()).isTrue();
  }

  // ---- 得意先の消去 ----

  @Test
  @DisplayName("消去は、氏名、メールアドレス、パスワードの情報を空にし、消した日時を入れ、版を 1 進め、ログインの状態を終える。何度行っても同じ")
  void anonymizesACustomer() {
    var id = register("e@example.com");

    var first = customers.anonymizeCustomer(id);
    var second = customers.anonymizeCustomer(id);

    assertThat(first.value().isAnonymized()).isTrue();
    assertThat(first.value().name()).isNull();
    assertThat(first.value().email()).isNull();
    assertThat(first.value().isActive()).isFalse();
    assertThat(second.value().version()).isEqualTo(first.value().version());
    assertThat(
            count(
                "SELECT count(*) FROM customer WHERE customer_id = '"
                    + id
                    + "' AND password_proof IS NULL AND anonymized_at IS NOT NULL"
                    + " AND NOT is_active AND NOT is_temporary AND temporary_expires_at IS NULL"))
        .isEqualTo(1);
    assertThat(count("SELECT count(*) FROM customer_session")).isZero();
  }

  @Test
  @DisplayName("消した得意先のログインの答えは、登録のないメールアドレスと同じ。同じメールアドレスで新しく登録でき、番号は別")
  void erasedCustomerLooksUnregisteredAndEmailIsReusable() {
    var id = register("f@example.com");
    var unregistered = customers.logIn("nobody@example.com", OWN).refusal().reason();
    customers.anonymizeCustomer(id);

    var afterErase = customers.logIn("f@example.com", OWN).refusal().reason();
    var grant = customers.register("新しい人", "f@example.com", OWN).value();
    var newId = customers.identifyCustomer(grant.sessionToken()).value().actor().id();

    assertThat(afterErase).isEqualTo(unregistered);
    assertThat(newId).isNotEqualTo(id);
    assertThat(count("SELECT count(*) FROM customer WHERE email = 'f@example.com'")).isEqualTo(1);
  }

  // ---- 休止 ----

  @Test
  @DisplayName("休止の行を読み書きでき、休止の旗が立っている間は担当者と得意先の確かめが service-suspended で断る")
  void serviceSuspension() {
    var grant = customers.register("山田 花子", "g@example.com", OWN).value();
    assertThat(accounts.getServiceState().isSuspended()).isFalse();

    var suspended = accounts.suspendService();
    flag.suspend("redoing");

    assertThat(suspended.isDone()).isTrue();
    assertThat(accounts.getServiceState().isSuspended()).isTrue();
    assertThat(accounts.getServiceState().reason()).isEqualTo("restore-redo");
    assertThat(customers.identifyCustomer(grant.sessionToken()).refusal().reason())
        .isEqualTo(Accounts.SERVICE_SUSPENDED);
    assertThat(accounts.identifyStaff(grant.sessionToken()).refusal().reason())
        .isEqualTo(Accounts.SERVICE_SUSPENDED);

    flag.clear();
    var resumed = accounts.resumeService();

    assertThat(resumed.isDone()).isTrue();
    assertThat(accounts.getServiceState().isSuspended()).isFalse();
    assertThat(customers.identifyCustomer(grant.sessionToken()).isDone()).isTrue();
  }

  @Test
  @DisplayName("休止の始まりと終わりは、何度行っても同じ")
  void suspendAndResumeAreIdempotent() {
    accounts.suspendService();
    var again = accounts.suspendService();
    accounts.resumeService();
    var resumeAgain = accounts.resumeService();

    assertThat(again.isDone()).isTrue();
    assertThat(resumeAgain.isDone()).isTrue();
    assertThat(count("SELECT count(*) FROM service_state")).isEqualTo(1);
  }

  @Test
  @DisplayName("全員のログインの状態を終える。社内と得意先の両方で、件数が保存場所と合い、何度行っても同じ")
  void endsAllSessions() {
    register("h@example.com");
    register("i@example.com");
    database
        .asOwner()
        .sql(
            "INSERT INTO staff_member (staff_id, name, is_admin, password_proof, is_temporary)"
                + " VALUES ('sato', '佐藤', false, 'なし', false);"
                + " INSERT INTO login_session (session_hash, account_kind, account_id, started_at,"
                + " last_used_at) VALUES (repeat('a', 64), 'staff', 'sato', now(), now())")
        .update();
    var expected =
        count("SELECT count(*) FROM customer_session")
            + count("SELECT count(*) FROM login_session");

    var ended = accounts.endAllSessions();
    var again = accounts.endAllSessions();

    assertThat(ended).isEqualTo(expected).isEqualTo(3);
    assertThat(again).isZero();
    assertThat(count("SELECT count(*) FROM customer_session")).isZero();
    assertThat(count("SELECT count(*) FROM login_session")).isZero();
  }
}
