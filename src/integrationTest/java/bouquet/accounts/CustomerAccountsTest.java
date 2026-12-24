package bouquet.accounts;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.shared.Actor;
import bouquet.shared.Refusal;
import bouquet.shared.Result;
import bouquet.shared.Secret;
import bouquet.shared.database.Transactions;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import bouquet.testing.Together;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Tag("u5")
@DisplayName("得意先の登録とログイン（BR29、NFR5、NFR8.7）")
class CustomerAccountsTest {
  private static final String START = "2026-04-01T00:00:00Z";
  private static final Secret OWN = new Secret("春の花束を つくる花屋さん");
  private static final Secret WRONG = new Secret("chigau-password-ok");
  private static final AtomicInteger VERIFIED = new AtomicInteger();

  private static TestDatabase database;
  private static TestClock clock;
  private static TestApp app;
  private static CustomerAccounts customers;
  private static Transactions transactions;
  private static final Actor SATO = Actor.staff("sato", false);

  /** 確かめた回数を数える。 */
  private static final class CountingPasswords extends Passwords {
    @Override
    String prove(Secret password) {
      observe();
      return super.prove(password);
    }

    @Override
    boolean matches(Secret password, String proof) {
      VERIFIED.incrementAndGet();
      observe();
      return super.matches(password, proof);
    }

    @Override
    void matchNobody(Secret password) {
      VERIFIED.incrementAndGet();
      observe();
      super.matchNobody(password);
    }

    /** 確かめの最中に、取引が開いているか、保存場所へのつなぎが束ねられているかを書き留める。 */
    private static void observe() {
      INSIDE.add(
          TransactionSynchronizationManager.isActualTransactionActive()
              || !TransactionSynchronizationManager.getResourceMap().isEmpty());
    }
  }

  /** 確かめの最中の様子。true は、取引かつなぎの中で確かめたこと。 */
  private static final List<Boolean> INSIDE = new CopyOnWriteArrayList<>();

  @BeforeAll
  static void start() {
    database = TestDatabase.migrated();
    clock = new TestClock(START);
    app =
        TestApp.withoutWeb(
            database.app(),
            clock,
            target ->
                target.registerBean(
                    "countingPasswords",
                    BeanPostProcessor.class,
                    () ->
                        new BeanPostProcessor() {
                          @Override
                          public Object postProcessAfterInitialization(Object bean, String name) {
                            return bean instanceof Passwords ? new CountingPasswords() : bean;
                          }
                        }));
    customers = app.get(CustomerAccounts.class);
    transactions = app.get(Transactions.class);
    database
        .asOwner()
        .sql(
            "INSERT INTO staff_member (staff_id, name, is_admin, password_proof, is_temporary)"
                + " VALUES ('sato', '佐藤', false, 'なし', false)")
        .update();
  }

  @AfterAll
  static void stop() {
    app.close();
  }

  @BeforeEach
  void clear() {
    clock.set(START);
    VERIFIED.set(0);
    INSIDE.clear();
    database
        .asOwner()
        .sql(
            "DELETE FROM customer_session; DELETE FROM customer_login_attempt;"
                + " DELETE FROM order_draft; DELETE FROM customer; DELETE FROM operation_entry")
        .update();
  }

  private String register(String email) {
    var grant = customers.register("山田 花子", email, OWN).value();
    var identity = customers.identifyCustomer(grant.sessionToken()).value();
    return identity.actor().id();
  }

  private int column(String id, String column) {
    return database
        .asOwner()
        .sql("SELECT " + column + " FROM customer WHERE customer_id = :id")
        .param("id", id)
        .query(Integer.class)
        .single();
  }

  @Test
  @DisplayName("パスワードの確かめは、取引の外で、つなぎを持たずに行う。取引で包めば、このテストが見つける（NFR5.1、NFR3.21）")
  void verifiesOutsideTransactionAndConnection() {
    // 見つける力の確かめ: 取引で包むと、確かめの最中に取引が見える。
    var passwords = app.get(Passwords.class);
    transactions.runInOneTransaction(
        SATO, () -> Result.done(passwords.runForCustomer(() -> passwords.prove(OWN))));
    assertThat(INSIDE).containsExactly(true);
    INSIDE.clear();

    // 登録（作る）、ログイン（合う、違う、いない）、新しいパスワード、仮のパスワードの後のログイン。
    var grant = customers.register("山田 花子", "inside@example.com", OWN).value();
    var actor = customers.identifyCustomer(grant.sessionToken()).value().actor();
    customers.logIn("inside@example.com", OWN);
    customers.logIn("inside@example.com", WRONG);
    customers.logIn("nobody@example.com", OWN);
    customers.changePassword(actor, new Secret("あたらしい はなたば 2026"));
    var version = column(actor.id(), "version");
    var issued = customers.issueTemporaryPassword(SATO, actor.id(), version).value();
    customers.logIn("inside@example.com", issued.password());

    assertThat(INSIDE).hasSizeGreaterThanOrEqualTo(7).containsOnly(false);
  }

  @Test
  @DisplayName("登録すると、そのままログインした状態になる。メールアドレスは小文字にそろえ、パスワードは元に戻せない形で残す")
  void registersAndLogsIn() {
    var grant = customers.register("山田 花子", " Hanako@Example.COM ", OWN).value();

    assertThat(grant.mustChangePassword()).isFalse();
    var identity = customers.identifyCustomer(grant.sessionToken()).value();
    assertThat(identity.actor().kind()).isEqualTo(Actor.Kind.CUSTOMER);
    assertThat(identity.actor().id()).matches("[0-9a-f]{32}");
    var row =
        database
            .asOwner()
            .sql("SELECT email, password_proof FROM customer")
            .query((rs, n) -> rs.getString(1) + "|" + rs.getString(2))
            .single();
    assertThat(row).startsWith("hanako@example.com|$argon2id$").doesNotContain("春の花束");
    assertThat(
            database
                .asOwner()
                .sql("SELECT session_hash FROM customer_session")
                .query(String.class)
                .single())
        .matches("[0-9a-f]{64}")
        .isNotEqualTo(grant.sessionToken().reveal());
  }

  @Test
  @DisplayName("入力の誤りは、全部の項目をまとめて返す。同じメールアドレスの登録は、使えるものと重なれば断る")
  void rejectsInvalidAndDuplicate() {
    var invalid = customers.register("", "bad", new Secret("short"));

    assertThat(invalid.refusal().fieldErrors())
        .extracting(error -> error.field())
        .containsExactly("name", "email", "password");

    register("a@example.com");
    assertThat(customers.register("別の人", "A@EXAMPLE.com", OWN).refusal().reason())
        .isEqualTo(CustomerAccounts.EMAIL_TAKEN);
  }

  @Test
  @DisplayName("ログインの 3 つの失敗（登録なし、パスワード違い、使えない得意先）は、同じ理由で断る")
  void threeFailuresLookTheSame() {
    var id = register("a@example.com");
    database
        .asOwner()
        .sql("UPDATE customer SET is_active = false WHERE customer_id = :id")
        .param("id", id)
        .update();
    register("b@example.com");

    var unknown = customers.logIn("nobody@example.com", OWN).refusal();
    var wrong = customers.logIn("b@example.com", WRONG).refusal();
    var stopped = customers.logIn("a@example.com", OWN).refusal();

    assertThat(unknown).isEqualTo(wrong).isEqualTo(stopped);
    assertThat(unknown.reason()).isEqualTo(CustomerAccounts.LOGIN_FAILED);
  }

  @Test
  @DisplayName("5 回の失敗で 15 分締め出し、期限の後は使える。成功すると数えが戻る。版は進まない")
  void locksAfterFiveFailures() {
    var id = register("a@example.com");
    var version = column(id, "version");
    for (var i = 1; i <= 4; i++) {
      assertThat(customers.logIn("a@example.com", WRONG).refusal().reason())
          .isEqualTo(CustomerAccounts.LOGIN_FAILED);
    }

    assertThat(customers.logIn("a@example.com", WRONG).refusal().reason())
        .isEqualTo(CustomerAccounts.LOGIN_LOCKED);
    var verifiedWhenLocked = VERIFIED.get();
    assertThat(customers.logIn("a@example.com", OWN).refusal().reason())
        .isEqualTo(CustomerAccounts.LOGIN_LOCKED);
    assertThat(VERIFIED.get()).as("締め出しの間は確かめない").isEqualTo(verifiedWhenLocked);

    clock.advance(Duration.ofMinutes(15).minusSeconds(1));
    assertThat(customers.logIn("a@example.com", OWN).refusal().reason())
        .isEqualTo(CustomerAccounts.LOGIN_LOCKED);
    clock.advance(Duration.ofSeconds(2));
    assertThat(customers.logIn("a@example.com", OWN).isDone()).isTrue();
    assertThat(
            database
                .asOwner()
                .sql("SELECT count(*) FROM customer_login_attempt")
                .query(Integer.class)
                .single())
        .isZero();
    assertThat(column(id, "version")).isEqualTo(version);
  }

  @Test
  @DisplayName("登録のないメールアドレスの失敗も、同じに数える。保存するのは要約だけで、メールアドレスは残らない")
  void countsUnknownEmailsByDigest() {
    for (var i = 0; i < 5; i++) {
      customers.logIn("ghost@example.com", WRONG);
    }

    assertThat(customers.logIn("ghost@example.com", WRONG).refusal().reason())
        .isEqualTo(CustomerAccounts.LOGIN_LOCKED);
    assertThat(
            database
                .asOwner()
                .sql("SELECT email_digest FROM customer_login_attempt")
                .query(String.class)
                .single())
        .matches("[0-9a-f]{64}")
        .doesNotContain("ghost");
  }

  @Test
  @DisplayName("同時の 10 回の失敗でも、確かめは 5 回に収まる（数えが先）")
  void countsBeforeVerifying() {
    register("a@example.com");
    VERIFIED.set(0);

    var results = Together.run(10, i -> customers.logIn("a@example.com", WRONG).isDone());

    assertThat(results).containsOnly(false);
    assertThat(VERIFIED.get()).isEqualTo(5);
  }

  @Test
  @DisplayName("ログインの状態は 60 分で切れ、確かめるたびに最後に使った日時が進む")
  void sessionExpiresAfterSixtyMinutes() {
    var grant = customers.register("山田", "a@example.com", OWN).value();

    clock.advance(Duration.ofMinutes(59));
    assertThat(customers.identifyCustomer(grant.sessionToken()).isDone()).isTrue();
    clock.advance(Duration.ofMinutes(59));
    assertThat(customers.identifyCustomer(grant.sessionToken()).isDone()).isTrue();
    clock.advance(Duration.ofMinutes(60));

    var refused = customers.identifyCustomer(grant.sessionToken()).refusal();
    assertThat(refused.reason()).isEqualTo(CustomerAccounts.SESSION_EXPIRED);
    assertThat(customers.identifyCustomer(grant.sessionToken()).refusal().reason())
        .isEqualTo(CustomerAccounts.NOT_LOGGED_IN);
  }

  @Test
  @DisplayName("ログアウトでログインの状態が消え、2 回呼んでも失敗にならない")
  void logsOut() {
    var grant = customers.register("山田", "a@example.com", OWN).value();

    customers.logOut(grant.sessionToken());
    customers.logOut(grant.sessionToken());

    assertThat(customers.identifyCustomer(grant.sessionToken()).refusal().reason())
        .isEqualTo(CustomerAccounts.NOT_LOGGED_IN);
  }

  @Test
  @DisplayName("停止中の得意先のログインは、次の確かめで終わる。requireActiveCustomer も断る")
  void stoppedCustomerIsRefused() {
    var grant = customers.register("山田", "a@example.com", OWN).value();
    var id = customers.identifyCustomer(grant.sessionToken()).value().actor().id();
    database
        .asOwner()
        .sql("UPDATE customer SET is_active = false WHERE customer_id = :id")
        .param("id", id)
        .update();

    assertThat(customers.identifyCustomer(grant.sessionToken()).refusal().reason())
        .isEqualTo(CustomerAccounts.ACCOUNT_STOPPED);
    var result =
        transactions.runInOneTransaction(
            Actor.customer(id), () -> customers.requireActiveCustomer(Actor.customer(id)));
    assertThat(result.refusal().reason()).isEqualTo(CustomerAccounts.ACCOUNT_STOPPED);
  }

  @Test
  @DisplayName("requireActiveCustomer は、まとまりの外では使えない。使える得意先は通す")
  void requireActiveCustomerNeedsTransaction() {
    var id = register("a@example.com");

    org.assertj.core.api.Assertions.assertThatThrownBy(
            () -> customers.requireActiveCustomer(Actor.customer(id)))
        .isInstanceOf(IllegalStateException.class);
    var ok =
        transactions.runInOneTransaction(
            Actor.customer(id), () -> customers.requireActiveCustomer(Actor.customer(id)));
    assertThat(ok.isDone()).isTrue();
  }

  @Test
  @DisplayName("仮のパスワードを出すと、24 時間使え、前のパスワードをすぐ使えなくし、ログインを終え、数えを消す。版が進む")
  void issuesTemporaryPassword() {
    var id = register("a@example.com");
    for (var i = 0; i < 3; i++) {
      customers.logIn("a@example.com", WRONG);
    }
    var version = column(id, "version");

    var issued = customers.issueTemporaryPassword(SATO, id, version).value();

    assertThat(issued.password().reveal()).hasSize(16);
    assertThat(column(id, "version")).isEqualTo(version + 1);
    assertThat(
            database
                .asOwner()
                .sql("SELECT count(*) FROM customer_session")
                .query(Integer.class)
                .single())
        .isZero();
    assertThat(
            database
                .asOwner()
                .sql("SELECT count(*) FROM customer_login_attempt")
                .query(Integer.class)
                .single())
        .isZero();
    assertThat(customers.logIn("a@example.com", OWN).refusal().reason())
        .isEqualTo(CustomerAccounts.LOGIN_FAILED);

    var grant = customers.logIn("a@example.com", issued.password()).value();
    assertThat(grant.mustChangePassword()).isTrue();
    var actor = customers.identifyCustomer(grant.sessionToken()).value().actor();
    assertThat(customers.mustChangePassword(actor)).isTrue();
    assertThat(
            database
                .asOwner()
                .sql(
                    "SELECT content || '|' || coalesce(personal_content, '') || '|' || customer_id"
                        + " FROM operation_entry WHERE operation_kind = 'customer.temporary-password-issued'")
                .query(String.class)
                .single())
        .isEqualTo("仮のパスワードを出した||" + id);
  }

  @Test
  @DisplayName("仮のパスワードの発行は、渡した版が違えば断り、先に出した値を残す。同じ送信の 2 回目は断られる")
  void staleVersionKeepsFirstPassword() {
    var id = register("a@example.com");
    var version = column(id, "version");
    var first = customers.issueTemporaryPassword(SATO, id, version).value();

    var second = customers.issueTemporaryPassword(SATO, id, version);

    assertThat(second.refusal().reason()).isEqualTo(Refusal.CHANGED_BY_OTHER);
    assertThat(customers.logIn("a@example.com", first.password()).isDone()).isTrue();
  }

  @Test
  @DisplayName("停止中の得意先と、ない番号には出さない。24 時間を過ぎた仮のパスワードは使えない")
  void temporaryPasswordLimits() {
    var id = register("a@example.com");
    var version = column(id, "version");
    var issued = customers.issueTemporaryPassword(SATO, id, version).value();

    assertThat(customers.issueTemporaryPassword(SATO, "f".repeat(32), 1).refusal().reason())
        .isEqualTo(Refusal.NOT_FOUND);
    assertThat(customers.issueTemporaryPassword(SATO, "bad", 1).refusal().reason())
        .isEqualTo(Refusal.NOT_FOUND);
    clock.advance(Duration.ofHours(24));
    assertThat(customers.logIn("a@example.com", issued.password()).refusal().reason())
        .isEqualTo(CustomerAccounts.TEMPORARY_EXPIRED);

    database
        .asOwner()
        .sql("UPDATE customer SET is_active = false WHERE customer_id = :id")
        .param("id", id)
        .update();
    assertThat(customers.issueTemporaryPassword(SATO, id, column(id, "version")).refusal().reason())
        .isEqualTo(CustomerAccounts.ACCOUNT_STOPPED);
  }

  @Test
  @DisplayName("パスワードの変更は、前のパスワードをすぐ使えなくし、版を進め、ほかのログインを終える。12 文字未満は断る")
  void changesPassword() {
    var grant = customers.register("山田", "a@example.com", OWN).value();
    var other = customers.logIn("a@example.com", OWN).value();
    var actor = customers.identifyCustomer(grant.sessionToken()).value().actor();
    var version = column(actor.id(), "version");
    var fresh = new Secret("あたらしい はなたば 2026");

    assertThat(customers.changePassword(actor, new Secret("short")).refusal().reason())
        .isEqualTo(CustomerAccounts.INVALID_LENGTH);
    var token = customers.changePassword(actor, fresh).value();

    assertThat(column(actor.id(), "version")).isEqualTo(version + 1);
    assertThat(customers.identifyCustomer(other.sessionToken()).refusal().reason())
        .isEqualTo(CustomerAccounts.NOT_LOGGED_IN);
    assertThat(customers.identifyCustomer(token).isDone()).isTrue();
    assertThat(customers.logIn("a@example.com", OWN).isDone()).isFalse();
    assertThat(customers.logIn("a@example.com", fresh).isDone()).isTrue();
  }

  @Test
  @DisplayName("仮のパスワードと同じ値には変えられない")
  void rejectsSameAsTemporary() {
    var id = register("a@example.com");
    var issued = customers.issueTemporaryPassword(SATO, id, column(id, "version")).value();
    var grant = customers.logIn("a@example.com", issued.password()).value();
    var actor = customers.identifyCustomer(grant.sessionToken()).value().actor();

    var refused = customers.changePassword(actor, issued.password());

    assertThat(refused.refusal().fieldErrors())
        .extracting(e -> e.field())
        .containsExactly("newPassword");
  }

  @Test
  @DisplayName("氏名の一部で探せる。% と _ は、そのままの文字として探す。個人情報を消した得意先は氏名を示さない")
  void findsByName() {
    var one = register("a@example.com");
    customers.register("山田 100%", "b@example.com", OWN);
    database
        .asOwner()
        .sql(
            "UPDATE customer SET name = NULL, email = NULL, password_proof = NULL, is_active = false,"
                + " anonymized_at = now() WHERE customer_id = :id")
        .param("id", one)
        .update();

    assertThat(customers.findCustomersByName("山田")).hasSize(1);
    assertThat(customers.findCustomersByName("%")).hasSize(1);
    assertThat(customers.findCustomersByName("_")).isEmpty();
    assertThat(customers.findCustomersByName("  ")).isEmpty();
    assertThat(customers.getCustomerNames(java.util.List.of(one, "x")))
        .containsExactly(new CustomerName(one, null, true));
  }

  @Test
  @DisplayName("期限切れのログインの状態と試行を、100 件ずつ消す")
  void purgesExpired() {
    var id = register("a@example.com");
    database
        .asOwner()
        .sql(
            "INSERT INTO customer_session (session_hash, customer_id, started_at, last_used_at)"
                + " SELECT md5(g::text) || md5(g::text), :id, :t, :t FROM generate_series(1, 250) g")
        .param("id", id)
        .param("t", java.sql.Timestamp.from(java.time.Instant.parse("2026-03-01T00:00:00Z")))
        .update();
    database
        .asOwner()
        .sql("INSERT INTO customer_login_attempt VALUES (repeat('a', 64), 1, NULL, :t)")
        .param("t", java.sql.Timestamp.from(java.time.Instant.parse("2026-03-01T00:00:00Z")))
        .update();

    assertThat(customers.purgeExpiredSessions(100)).isEqualTo(100);
    assertThat(customers.purgeExpiredSessions(100)).isEqualTo(100);
    assertThat(customers.purgeExpiredSessions(100)).isEqualTo(50);
    assertThat(customers.purgeExpiredSessions(100)).isZero();
    assertThat(customers.purgeExpiredAttempts(100)).isEqualTo(1);
    assertThat(
            database
                .asOwner()
                .sql("SELECT count(*) FROM customer_session")
                .query(Integer.class)
                .single())
        .isEqualTo(1);
  }
}
