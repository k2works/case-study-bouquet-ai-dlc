package bouquet.accounts;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.shared.Actor;
import bouquet.shared.FieldError;
import bouquet.shared.Result;
import bouquet.shared.Secret;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import bouquet.testing.Together;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u1")
@DisplayName("担当者とログイン（BR3、AC2.2.1 から AC2.2.3、AC2.3.5、NFR4.1、NFR5）")
class AccountsTest {
  private static final Actor COMMAND = Actor.system("create-admin");
  private static final String START = "2026-04-01T00:00:00Z";
  private static final Secret WRONG = new Secret("chigau-password");
  private static final Secret OWN = new Secret("春の 花束を つくる花屋");

  private static TestDatabase database;
  private static TestClock clock;
  private static TestApp app;
  private static Accounts accounts;

  @BeforeAll
  static void start() {
    database = TestDatabase.migrated();
    clock = new TestClock(START);
    app = TestApp.withoutWeb(database.app(), clock);
    accounts = app.get(Accounts.class);
  }

  @AfterAll
  static void stop() {
    app.close();
  }

  @BeforeEach
  void clear() {
    clock.set(START);
    database.asOwner().sql("DELETE FROM login_session; DELETE FROM staff_member").update();
  }

  // ---- 最初の管理者 ----

  @Test
  @DisplayName("最初の管理者を作ると、24 時間使える 16 文字の仮のパスワードを 1 回だけ返し、元に戻せない形で残す")
  void createsFirstAdmin() {
    var issued = accounts.createFirstAdmin(COMMAND, "sato", "佐藤 花子").value();

    assertThat(issued.password().reveal()).hasSize(16).matches("[A-Za-z2-9]+");
    assertThat(issued.password().reveal()).doesNotContainPattern("[0O1lIo]");
    assertThat(issued.expiresAt()).isEqualTo(Instant.parse("2026-04-02T00:00:00Z"));
    assertThat(column("password_proof"))
        .startsWith("$argon2id$")
        .contains("m=19456,")
        .doesNotContain(issued.password().reveal());
    assertThat(accounts.getDisplayNames(List.of("sato", "dare")))
        .containsExactly(new bouquet.accounts.DisplayName("sato", "佐藤 花子"));
  }

  @Test
  @DisplayName("管理者がいれば作らない。同時に 2 回動かしても、1 人だけができる")
  void createsOnlyOneAdmin() {
    var results =
        Together.run(2, i -> accounts.createFirstAdmin(COMMAND, "admin-" + i, "管理者").isDone());

    assertThat(results).containsExactlyInAnyOrder(true, false);
    assertThat(reasonOf(accounts.createFirstAdmin(COMMAND, "sato", "佐藤")))
        .isEqualTo("admin-exists");
  }

  @Test
  @DisplayName("担当者 ID と氏名の誤りは、まとめて返す")
  void rejectsInvalidAdmin() {
    var result = accounts.createFirstAdmin(COMMAND, "佐藤", "");

    assertThat(result.refusal().fieldErrors())
        .extracting(FieldError::field)
        .containsExactly("staffId", "name");
  }

  @Test
  @DisplayName("仮のパスワードを出し直すと、前のパスワードとログインは使えず、停止も解ける。使える管理者だけが対象")
  void reissuesPassword() {
    var first = createAdmin();
    var session = accounts.logIn("sato", first).value().sessionToken();
    failTimes(5);

    var second = accounts.reissueAdminPassword(COMMAND, "sato").value().password();

    assertThat(reasonOf(accounts.identifyStaff(session))).isEqualTo("not-logged-in");
    assertThat(reasonOf(accounts.logIn("sato", first))).isEqualTo("login-failed");
    assertThat(accounts.logIn("sato", second).value().mustChangePassword()).isTrue();
    assertThat(reasonOf(accounts.reissueAdminPassword(COMMAND, "dare"))).isEqualTo("not-found");
    database.asOwner().sql("UPDATE staff_member SET is_active = false").update();
    assertThat(reasonOf(accounts.reissueAdminPassword(COMMAND, "sato"))).isEqualTo("not-found");
  }

  // ---- ログイン ----

  @Test
  @DisplayName("ID がないときも、パスワードが違うときも、同じ理由で、同じくらいの手間をかけて断る")
  void refusesAlike() {
    createAdmin();

    var unknown =
        fastest(
            () -> assertThat(reasonOf(accounts.logIn("dare", WRONG))).isEqualTo("login-failed"));
    var wrong =
        fastest(
            () -> assertThat(reasonOf(accounts.logIn("sato", WRONG))).isEqualTo("login-failed"));

    assertThat(unknown).isGreaterThan(wrong.dividedBy(2));
    assertThat(reasonOf(accounts.logIn("\u0000' OR 1=1", WRONG))).isEqualTo("login-failed");
  }

  @Test
  @DisplayName("5 回目の失敗で止まり、正しいパスワードでも断る。ちょうど 15 分で入れる")
  void locksAfterFiveFailures() {
    var password = createAdmin();

    assertThat(failTimes(5))
        .containsExactly(
            "login-failed", "login-failed", "login-failed", "login-failed", "login-locked");
    clock.advance(Duration.ofMinutes(15).minusSeconds(1));
    assertThat(reasonOf(accounts.logIn("sato", password))).isEqualTo("login-locked");
    clock.advance(Duration.ofSeconds(1));
    assertThat(accounts.logIn("sato", password).isDone()).isTrue();
    assertThat(column("failed_count")).isEqualTo("0");
  }

  @Test
  @DisplayName("停止が解けた後の失敗は、1 回目から数え直す。4 回失敗しても、入れたら 0 に戻る")
  void restartsCounting() {
    var password = createAdmin();
    failTimes(5);
    clock.advance(Duration.ofMinutes(15));

    assertThat(failTimes(4)).containsOnly("login-failed");
    assertThat(accounts.logIn("sato", password).isDone()).isTrue();
    assertThat(failTimes(4)).containsOnly("login-failed");
  }

  @Test
  @DisplayName("違うパスワードを同時に 10 回試しても、確かめるのは 5 回まで")
  void countsConcurrentFailures() {
    createAdmin();

    var reasons = Together.run(10, i -> reasonOf(accounts.logIn("sato", WRONG)));

    assertThat(reasons).filteredOn("login-failed"::equals).hasSize(4);
    assertThat(reasons).filteredOn("login-locked"::equals).hasSize(6);
    assertThat(column("failed_count")).isEqualTo("5");
  }

  @Test
  @DisplayName("仮のパスワードは、ちょうど 24 時間で使えず、失敗の回数にも数えない")
  void expiresTemporaryPassword() {
    var password = createAdmin();
    failTimes(2);
    clock.advance(Duration.ofHours(24));

    assertThat(reasonOf(accounts.logIn("sato", password))).isEqualTo("temporary-expired");
    assertThat(column("failed_count")).isEqualTo("2");
  }

  @Test
  @DisplayName("使えない担当者には、パスワードが正しいときだけ、使えないことを示す")
  void refusesStoppedStaff() {
    var password = createAdmin();
    var session = accounts.logIn("sato", password).value().sessionToken();
    database.asOwner().sql("UPDATE staff_member SET is_active = false").update();

    assertThat(reasonOf(accounts.logIn("sato", WRONG))).isEqualTo("login-failed");
    assertThat(reasonOf(accounts.logIn("sato", password))).isEqualTo("account-stopped");
    assertThat(reasonOf(accounts.identifyStaff(session))).isEqualTo("account-stopped");
    assertThat(sessionCount()).isZero();
  }

  // ---- ログインの状態 ----

  @Test
  @DisplayName("操作のたびに 8 時間延び、ちょうど 8 時間で切れて、消える。残り時間の問い合わせでは延びない")
  void expiresIdleSession() {
    var session = loggedIn();

    clock.advance(Duration.ofHours(7));
    assertThat(accounts.identifyStaff(session).value().actor())
        .isEqualTo(Actor.staff("sato", true));
    clock.advance(Duration.ofHours(7));
    assertThat(accounts.remainingTime(session)).contains(Duration.ofHours(1));
    clock.advance(Duration.ofHours(1));

    assertThat(accounts.remainingTime(session)).isEmpty();
    var refusal = accounts.identifyStaff(session).refusal();
    assertThat(refusal.reason()).isEqualTo("session-expired");
    assertThat(refusal.details()).isEqualTo(SessionExpiry.IDLE);
    assertThat(sessionCount()).isZero();
    assertThat(reasonOf(accounts.identifyStaff(session))).isEqualTo("not-logged-in");
  }

  @Test
  @DisplayName("仮のパスワードのままのログインは、24 時間の期限で終わる")
  void expiresTemporarySession() {
    var session = accounts.logIn("sato", createAdmin()).value().sessionToken();
    for (var hour = 7; hour < 24; hour += 7) {
      clock.advance(Duration.ofHours(7));
      assertThat(accounts.identifyStaff(session).value().mustChangePassword()).isTrue();
    }
    clock.advance(Duration.ofHours(3));

    var refusal = accounts.identifyStaff(session).refusal();
    assertThat(refusal.reason()).isEqualTo("session-expired");
    assertThat(refusal.details()).isEqualTo(SessionExpiry.TEMPORARY_PASSWORD);
    assertThat(sessionCount()).isZero();
  }

  @Test
  @DisplayName("機器に渡す値は推測できない長さで、保存場所には同じものを残さない")
  void neverStoresToken() {
    var token = loggedIn().reveal();

    assertThat(token).matches("[A-Za-z0-9_-]{43}");
    var stored =
        database
            .asOwner()
            .sql("SELECT session_hash FROM login_session")
            .query(String.class)
            .single();
    assertThat(stored).hasSize(64).doesNotContain(token);
    assertThat(reasonOf(accounts.identifyStaff(new Secret(stored)))).isEqualTo("not-logged-in");
  }

  @Test
  @DisplayName("ログアウトは今の機器だけを終える。切れたログインは、次に入ったときに片付く")
  void logsOutOneDevice() {
    var password = createAdmin();
    var first = accounts.logIn("sato", password).value().sessionToken();
    var second = accounts.logIn("sato", password).value().sessionToken();

    accounts.logOut(first);
    accounts.logOut(first);

    assertThat(reasonOf(accounts.identifyStaff(first))).isEqualTo("not-logged-in");
    assertThat(accounts.identifyStaff(second).isDone()).isTrue();
    clock.advance(Duration.ofHours(8));
    accounts.logIn("sato", password);
    assertThat(sessionCount()).isEqualTo(1);
  }

  // ---- 新しいパスワード ----

  @Test
  @DisplayName("新しいパスワードを決めると、前のログインがすべて終わり、新しいログインで続けられる")
  void changesPassword() {
    var temporary = createAdmin();
    var device = accounts.logIn("sato", temporary).value().sessionToken();
    var other = accounts.logIn("sato", temporary).value().sessionToken();

    var renewed = accounts.changePassword(Actor.staff("sato", true), OWN).value();

    assertThat(reasonOf(accounts.identifyStaff(device))).isEqualTo("not-logged-in");
    assertThat(reasonOf(accounts.identifyStaff(other))).isEqualTo("not-logged-in");
    assertThat(accounts.identifyStaff(renewed).value().mustChangePassword()).isFalse();
    assertThat(reasonOf(accounts.logIn("sato", temporary))).isEqualTo("login-failed");
    clock.advance(Duration.ofDays(30));
    assertThat(accounts.logIn("sato", OWN).value().mustChangePassword()).isFalse();
  }

  @Test
  @DisplayName("12 から 64 文字のほかと、仮のパスワードと同じものは断る。前後の空白も文字と数える")
  void rejectsUnusablePassword() {
    var temporary = createAdmin();
    var actor = Actor.staff("sato", true);

    assertThat(reasonOf(accounts.changePassword(actor, new Secret("a".repeat(11)))))
        .isEqualTo("invalid-length");
    assertThat(reasonOf(accounts.changePassword(actor, new Secret("a".repeat(65)))))
        .isEqualTo("invalid-length");
    assertThat(accounts.changePassword(actor, temporary).refusal().fieldErrors())
        .containsExactly(new FieldError("newPassword", "仮のパスワードとは違うものにしてください。"));
    var longest = "　" + "花".repeat(62) + " ";
    assertThat(accounts.changePassword(actor, new Secret(longest)).isDone()).isTrue();
    assertThat(reasonOf(accounts.logIn("sato", new Secret(longest.strip()))))
        .isEqualTo("login-failed");
    assertThat(accounts.logIn("sato", new Secret(longest)).isDone()).isTrue();
  }

  @Test
  @DisplayName("管理者だけを通す")
  void requiresAdmin() {
    assertThat(accounts.requireAdmin(Actor.staff("sato", true)).isDone()).isTrue();
    assertThat(reasonOf(accounts.requireAdmin(Actor.staff("ito", false)))).isEqualTo("admin-only");
  }

  // ---- 前提 ----

  private static Secret createAdmin() {
    return accounts.createFirstAdmin(COMMAND, "sato", "佐藤 花子").value().password();
  }

  /** 新しいパスワードを決め終えた担当者のログイン。 */
  private static Secret loggedIn() {
    createAdmin();
    return accounts.changePassword(Actor.staff("sato", true), OWN).value();
  }

  private static List<String> failTimes(int count) {
    return java.util.stream.IntStream.range(0, count)
        .mapToObj(i -> reasonOf(accounts.logIn("sato", WRONG)))
        .toList();
  }

  private static String reasonOf(Result<?> result) {
    return result.isDone() ? "done" : result.refusal().reason();
  }

  private static Duration fastest(Runnable work) {
    var best = Duration.ofDays(1);
    for (var i = 0; i < 3; i++) {
      var start = System.nanoTime();
      work.run();
      var time = Duration.ofNanos(System.nanoTime() - start);
      best = time.compareTo(best) < 0 ? time : best;
    }
    return best;
  }

  private static String column(String name) {
    return database
        .asOwner()
        .sql("SELECT %s::text FROM staff_member".formatted(name))
        .query(String.class)
        .single();
  }

  private static int sessionCount() {
    return database
        .asOwner()
        .sql("SELECT count(*) FROM login_session")
        .query(Integer.class)
        .single();
  }
}
