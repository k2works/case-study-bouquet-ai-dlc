package com.bouquet.accounts.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.accounts.parts.OperatorCheck;
import com.bouquet.accounts.parts.Requirement;
import com.bouquet.accounts.screen.AccountsScreen;
import com.bouquet.accounts.screen.Credentials;
import com.bouquet.accounts.screen.LoginTicket;
import com.bouquet.shared.FieldError;
import com.bouquet.shared.FieldReason;
import com.bouquet.shared.OperatorKind;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import com.bouquet.testing.BrokenInsert;
import com.bouquet.testing.Concurrently;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.TestAccounts;
import com.bouquet.testing.TestClock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;

/** ログインの段と停止の決まりを確かめます（BR9.1〜BR9.6、NFR4.7〜NFR4.9、NFR4.14、NFR8.8、NFR8.9、NFR8.11）。 */
@Tag("u2")
@Import(CountingPasswords.class)
@ExtendWith(OutputCaptureExtension.class)
class LoginProtectionTest extends DatabaseTest {

  private static final String WRONG = UUID.randomUUID().toString();
  private static final String NOBODY = "nobody@example.com";

  @Autowired private AccountsScreen accounts;
  @Autowired private OperatorCheck operatorCheck;
  @Autowired private TestAccounts testAccounts;
  @Autowired private CountingPasswords.Counter passwords;

  private Credentials taro;

  @BeforeEach
  void 得意先を作り_数を戻す() {
    taro = testAccounts.customer("例 太郎", "taro@example.com");
    passwords.reset();
  }

  @Test
  void 続けて_5_回失敗すると止まり_15_分たつまで_正しい情報でも断る() {
    for (int i = 0; i < 4; i++) {
      assertThat(login(taro.email(), WRONG)).isEqualTo(mismatch());
    }
    assertThat(login(taro.email(), WRONG)).isEqualTo(stopped());

    testClock.set(TestClock.DEFAULT_NOW.plusMinutes(15).minusSeconds(1));
    assertThat(login(taro)).isEqualTo(stopped());
    assertThat(passwords.total()).as("停止中は計算しない").isEqualTo(5);

    testClock.set(TestClock.DEFAULT_NOW.plusMinutes(15));
    assertThat(login(taro)).isInstanceOf(Result.Ok.class);
    assertThat(countOf("accounts.login_failure")).isZero();
  }

  @Test
  void スタッフも_5_回で止まり_得意先の失敗とは別に数える() {
    Credentials staff = testAccounts.staff("taro@example.com", Role.FLORIST);
    for (int i = 0; i < 4; i++) {
      login(taro.email(), WRONG);
      assertThat(loginStaff(staff.email(), WRONG)).isEqualTo(mismatch());
    }

    assertThat(loginStaff(staff.email(), WRONG)).isEqualTo(stopped());

    assertThat(accounts.loginStaff(SessionToken.NONE, staff)).isEqualTo(stopped());
    assertThat(login(taro)).isInstanceOf(Result.Ok.class);
  }

  @Test
  void 成功すると記録が消え_次の失敗は_1_回目になる() {
    for (int i = 0; i < 4; i++) {
      login(taro.email(), WRONG);
    }
    assertThat(login(taro)).isInstanceOf(Result.Ok.class);

    assertThat(login(taro.email(), WRONG)).isEqualTo(mismatch());

    assertThat(failedCount()).isEqualTo(1);
  }

  @Test
  void 登録のないアドレスでも_答えと計算の回数と記録が_同じになる() {
    List<Object> known = answersOfSixFailures(taro.email());
    int computedForKnown = passwords.total();
    Map<String, Object> knownRecord = onlyFailure();
    jdbc.update("delete from accounts.login_failure");
    passwords.reset();

    List<Object> unknown = answersOfSixFailures(NOBODY);

    assertThat(unknown).isEqualTo(known);
    assertThat(passwords.total()).isEqualTo(computedForKnown).isEqualTo(5);
    assertThat(onlyFailure()).isEqualTo(knownRecord);
  }

  @Test
  void 大文字と空白だけが違うアドレスも_合わせて_5_回で止まる() {
    for (String email :
        List.of("taro@example.com", "TARO@example.com", " taro@example.com", "Taro@Example.com ")) {
      assertThat(login(email, WRONG)).isEqualTo(mismatch());
    }

    assertThat(login("taro@example.COM", WRONG)).isEqualTo(stopped());
    assertThat(jdbc.queryForObject("select email_key from accounts.login_failure", String.class))
        .matches("[0-9a-f]{64}");
  }

  @Test
  void 停止されたスタッフは_正しいパスワードでも断り_回数に入れ_注意のログを残す(CapturedOutput output) {
    Credentials staff = testAccounts.staff("staff@example.com", Role.FLORIST);
    jdbc.update("update accounts.staff_member set active = false");

    assertThat(accounts.loginStaff(SessionToken.NONE, staff)).isEqualTo(mismatch());

    assertThat(failedCount()).isEqualTo(1);
    assertThat(countOf("accounts.login_session")).isZero();
    assertThat(output).containsOnlyOnce("type=STAFF_INACTIVE");
  }

  @ParameterizedTest
  @CsvSource(
      nullValues = "null",
      value = {
        "null, null, email password",
        "'', aikotoba, email",
        "'　 ', aikotoba, email",
        "taro@example.com, '', password"
      })
  void 空の欄は_欄ごとの理由で断り_計算も記録もしない(String email, String password, String fields) {
    List<FieldError> errors = new ArrayList<>();
    for (String field : fields.split(" ")) {
      errors.add(new FieldError(field, FieldReason.EMPTY));
    }

    assertThat(login(email, password)).isEqualTo(Result.invalid(errors));

    assertThat(passwords.total()).isZero();
    assertThat(countOf("accounts.login_failure")).isZero();
  }

  @ParameterizedTest
  @CsvSource({"254, 128, 1", "255, 128, 0", "254, 129, 0"})
  void 長すぎる値は_計算も記録もせずに断る(int emailLength, int passwordLength, int counted) {
    String email = "a".repeat(emailLength - 12) + "@example.com";

    assertThat(login(email, "あ".repeat(passwordLength))).isEqualTo(mismatch());

    assertThat(passwords.total()).isEqualTo(counted);
    assertThat(countOf("accounts.login_failure")).isEqualTo(counted);
  }

  @Test
  void 保存できない文字を含むアドレスも_同じに数えて断る() {
    for (int i = 0; i < 4; i++) {
      assertThat(login("こわれた\u0000入力", WRONG)).isEqualTo(mismatch());
    }

    assertThat(login("こわれた\u0000入力", WRONG)).isEqualTo(stopped());
  }

  @Test
  void 同時に_10_件失敗しても_数え落とさず_照合は_5_回までである(CapturedOutput output) throws InterruptedException {
    List<Result<LoginTicket>> results = Concurrently.run(10, () -> login(taro.email(), WRONG));

    assertThat(results).filteredOn(mismatch()::equals).hasSize(4);
    assertThat(results).filteredOn(stopped()::equals).hasSize(6);
    assertThat(passwords.total()).isEqualTo(5);
    assertThat(failedCount()).isEqualTo(5);
    assertThat(output).containsOnlyOnce("type=LOGIN_LOCKED");
  }

  @Test
  void 成功と失敗が同時に届いても_故障にならず_どちらかの順の結果が残る() throws InterruptedException {
    AtomicInteger order = new AtomicInteger();

    List<Result<LoginTicket>> results =
        Concurrently.run(
            4, () -> order.getAndIncrement() % 2 == 0 ? login(taro) : login(taro.email(), WRONG));

    assertThat(results).noneMatch(Result.Failed.class::isInstance);
    assertThat(results).filteredOn(Result.Ok.class::isInstance).hasSize(2);
    assertThat(countOf("accounts.login_session")).isEqualTo(2);
    assertThat(countOf("accounts.login_failure")).isLessThanOrEqualTo(1);
  }

  @Test
  void 失敗を記録できなければ_正しい情報でも通さず_計算もせずに_故障とする() {
    try (var _ = new BrokenInsert(jdbc, "accounts.login_failure", "true")) {
      assertThat(login(taro)).isEqualTo(Result.failed());
    }

    assertThat(passwords.total()).isZero();
    assertThat(countOf("accounts.login_session")).isZero();
  }

  @Test
  void ログインを作れなければ_故障とし_前のログインと数えた_1_回が残る() {
    SessionToken before = tokenOf(login(taro));

    try (var _ = new BrokenInsert(jdbc, "accounts.login_session", "true")) {
      assertThat(accounts.loginCustomer(before, taro)).isEqualTo(Result.failed());
    }

    assertThat(failedCount()).isEqualTo(1);
    assertThat(accounts.currentOperator(before)).isInstanceOf(Result.Ok.class);
  }

  @Test
  void 掃除に失敗しても_ログインは成功し_注意のログを残す(CapturedOutput output) {
    jdbc.update(
        """
        insert into accounts.login_failure (account_kind, email_key, failed_count, last_failed_at)
        values ('STAFF', repeat('a', 64), 1, '2026-12-01T10:00:00+09:00')
        """);
    jdbc.execute(
        """
        create function public.break_delete() returns trigger language plpgsql as
        $$ begin raise exception 'こわしました'; end $$
        """);
    jdbc.execute(
        """
        create trigger break_delete before delete on accounts.login_failure for each row
        when (old.account_kind = 'STAFF') execute function public.break_delete()
        """);
    try {
      assertThat(login(taro)).isInstanceOf(Result.Ok.class);
    } finally {
      jdbc.execute("drop trigger break_delete on accounts.login_failure");
      jdbc.execute("drop function public.break_delete()");
    }

    assertThat(output)
        .containsOnlyOnce("type=CLEANUP_FAILED")
        .doesNotContain("kind=fault", "こわしました");
  }

  @Test
  void 古い記録は_成功でも失敗でも_ログインのたびに_100_件ずつ消える() {
    jdbc.update(
        """
        insert into accounts.login_session (session_id, account_kind, account_id, last_activity_at)
        select lpad(n::text, 64, '0'), 'CUSTOMER', 1, '2026-12-01T10:00:00+09:00'
        from generate_series(1, 250) n
        """);

    login(NOBODY, WRONG);
    assertThat(countOf("accounts.login_session")).isEqualTo(150);
    login(taro);
    login(NOBODY, WRONG);

    assertThat(countOf("accounts.login_session")).as("新しいログインだけが残る").isEqualTo(1);
  }

  @Test
  void 計算の間は_データベースの接続を持たない() {
    AtomicInteger inUse = new AtomicInteger();
    passwords.beforeEach(() -> inUse.addAndGet(connectionsInUse()));

    login(taro);
    accounts.registerCustomer(
        SessionToken.NONE, testAccounts.registration("例 次郎", "jiro@example.com"));

    assertThat(passwords.total()).isEqualTo(2);
    assertThat(inUse).hasValue(0);
  }

  @Test
  void 別々のアドレスで_30_件を送っても_同時の計算は_8_回までで_ログインしている人は使える() throws InterruptedException {
    SessionToken token = tokenOf(login(taro));
    passwords.reset();
    AtomicInteger number = new AtomicInteger();

    List<Result<LoginTicket>> results =
        Concurrently.run(
            30,
            () -> {
              Result<LoginTicket> result =
                  login("person-" + number.getAndIncrement() + "@example.com", WRONG);
              assertThat(operatorCheck.check(token, Requirement.customer()))
                  .isInstanceOf(Result.Ok.class);
              return result;
            });

    // 2 秒待っても番が来なかった人は、計算も数えることもせずに、故障として断ります
    long computed = results.stream().filter(mismatch()::equals).count();
    assertThat(results).filteredOn(Result.Failed.class::isInstance).hasSize(30 - (int) computed);
    assertThat(computed).isGreaterThanOrEqualTo(8);
    assertThat(passwords.total()).isEqualTo((int) computed);
    assertThat(countOf("accounts.login_failure")).isEqualTo((int) computed);
    assertThat(passwords.mostRunning()).isBetween(2, 8);
  }

  @Test
  void 同じアドレスで_10_件が並んでいても_ほかのアドレスのログインと操作は待たない() {
    Credentials jiro = testAccounts.customer("例 次郎", "jiro@example.com");
    List<CompletableFuture<Result<LoginTicket>>> queued = new ArrayList<>();

    try (CountingPasswords.Hold hold = passwords.hold(WRONG, 5)) {
      for (int i = 0; i < 10; i++) {
        queued.add(
            CompletableFuture.supplyAsync(
                () -> login(taro.email(), WRONG), runnable -> new Thread(runnable).start()));
      }
      hold.awaitEntered();

      SessionToken token = tokenOf(login(jiro));
      assertThat(operatorCheck.check(token, Requirement.customer())).isInstanceOf(Result.Ok.class);
    }

    assertThat(queued).extracting(CompletableFuture::join).filteredOn(stopped()::equals).hasSize(6);
  }

  @Test
  void 記録を_1_件だけ消すと_停止が解けて_続けてログインできる(@Autowired LoginFailures loginFailures) {
    for (int i = 0; i < 5; i++) {
      login(taro.email(), WRONG);
    }
    assertThat(login(taro)).isEqualTo(stopped());

    loginFailures.forget(OperatorKind.CUSTOMER, " TARO@example.com");

    assertThat(login(taro)).isInstanceOf(Result.Ok.class);
  }

  private List<Object> answersOfSixFailures(String email) {
    List<Object> answers = new ArrayList<>();
    for (int i = 0; i < 6; i++) {
      answers.add(login(email, WRONG));
    }
    return answers;
  }

  private Result<LoginTicket> login(Credentials credentials) {
    return accounts.loginCustomer(SessionToken.NONE, credentials);
  }

  private Result<LoginTicket> login(String email, String password) {
    return login(new Credentials(email, password));
  }

  private Result<LoginTicket> loginStaff(String email, String password) {
    return accounts.loginStaff(SessionToken.NONE, new Credentials(email, password));
  }

  private int failedCount() {
    return jdbc.queryForObject("select failed_count from accounts.login_failure", Integer.class);
  }

  private Map<String, Object> onlyFailure() {
    return jdbc.queryForMap(
        """
        select account_kind, length(email_key) as key_length, failed_count, last_failed_at,
          locked_until
        from accounts.login_failure
        """);
  }

  private static SessionToken tokenOf(Result<LoginTicket> result) {
    assertThat(result).isInstanceOf(Result.Ok.class);
    return ((Result.Ok<LoginTicket>) result).value().token();
  }

  private static Result<LoginTicket> mismatch() {
    return Result.refused(RefusalReason.CREDENTIALS_MISMATCH);
  }

  private static Result<LoginTicket> stopped() {
    return Result.refused(RefusalReason.LOGIN_STOPPED);
  }
}
