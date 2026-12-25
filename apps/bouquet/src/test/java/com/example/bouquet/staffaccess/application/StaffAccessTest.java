package com.example.bouquet.staffaccess.application;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.example.bouquet.TestPasswords;
import com.example.bouquet.shared.FieldError;
import com.example.bouquet.shared.SecretText;
import com.example.bouquet.shared.operationlog.OperationLog;
import com.example.bouquet.staffaccess.domain.PasswordHasher;
import com.example.bouquet.staffaccess.domain.SessionIds;
import com.example.bouquet.staffaccess.domain.StaffAccount;
import com.example.bouquet.staffaccess.domain.StaffAccountRepository;
import com.example.bouquet.staffaccess.domain.StaffSession;
import com.example.bouquet.staffaccess.domain.StaffSessionRepository;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;

@Tag("u1")
@Tag("u3")
@DisplayName("スタッフの登録とログインの決まり")
class StaffAccessTest {

  private static final OffsetDateTime NOON = OffsetDateTime.parse("2026-12-19T12:00:00+09:00");

  private final MemoryAccounts accounts = new MemoryAccounts();
  private final MemorySessions sessions = new MemorySessions();
  private final RecordingHasher hasher = new RecordingHasher();
  private final StaffAccess staffAccess = staffAccessWith(new LoginFailures());
  private final Logger logger = (Logger) LoggerFactory.getLogger("bouquet");
  private final List<ListAppender<ILoggingEvent>> appenders = new ArrayList<>();

  private final String password = TestPasswords.random(12);

  @Test
  @DisplayName("登録すると、名前の前後の空白を除き、パスワードは変換した形だけで保存する")
  void registersTrimmedNamesAndHashedPassword() {
    RegistrationResult result = register(" hanako ", "　架空 花子 ", password);

    assertThat(result).isInstanceOf(RegistrationResult.Registered.class);
    assertThat(accounts.saved)
        .containsExactly(
            Map.entry("hanako", new StaffAccount("hanako", "架空 花子", "hash:" + password, true)));
  }

  @Test
  @DisplayName("空の項目をすべて示し、登録しない")
  void reportsEveryMissingField() {
    assertThat(register("  ", "", ""))
        .isEqualTo(
            new RegistrationResult.InvalidInput(
                List.of(
                    FieldError.required("loginName"),
                    FieldError.required("displayName"),
                    FieldError.required("password"))));
    assertThat(accounts.saved).isEmpty();
  }

  @Test
  @DisplayName("11 文字のパスワードは、下限の 12 を添えて断る")
  void refusesShortPassword() {
    assertThat(register("hanako", "架空 花子", TestPasswords.random(11)))
        .isEqualTo(
            new RegistrationResult.InvalidInput(List.of(FieldError.tooShort("password", 12))));
    assertThat(accounts.saved).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(strings = {"            ", "ああああああああああああ", "😀😀😀😀😀😀😀😀😀😀😀😀"})
  @DisplayName("12 文字なら、空白だけでも、どの種類の文字でも登録できる")
  void acceptsAnyKindOfCharacters(String twelveCharacters) {
    assertThat(register("hanako", "架空 花子", twelveCharacters))
        .isInstanceOf(RegistrationResult.Registered.class);
  }

  @Test
  @DisplayName("見た目の 1 文字を 2 つと数えず、絵文字 11 文字は断る")
  void countsCharactersNotUnits() {
    assertThat(register("hanako", "架空 花子", "😀".repeat(11)))
        .isInstanceOf(RegistrationResult.InvalidInput.class);
  }

  @Test
  @Tag("u7")
  @DisplayName("同じログイン名は、利用を止めた人でも AlreadyExists で、前のスタッフを変えない（BR36.1）")
  void duplicateLoginNameIsFault() {
    register("hanako", "架空 花子", password);
    register("taro", "架空 太郎", password);
    accounts.deactivate("taro");
    StaffAccount hanako = accounts.saved.get("hanako");
    StaffAccount taro = accounts.saved.get("taro");

    assertThat(register(" hanako ", "別の人", TestPasswords.random(12)))
        .isEqualTo(new RegistrationResult.AlreadyExists());
    assertThat(register("taro", "別の人", TestPasswords.random(12)))
        .isEqualTo(new RegistrationResult.AlreadyExists());
    assertThat(accounts.saved).containsEntry("hanako", hanako).containsEntry("taro", taro);
  }

  @Test
  @Tag("u7")
  @DisplayName("探したあとに同じ名前が先に入ったときも、AlreadyExists にする（BR36.1）")
  void racingRegistrationIsAlreadyExists() {
    register("hanako", "架空 花子", password);
    accounts.hideOnFind = true;

    assertThat(register("hanako", "別の人", TestPasswords.random(12)))
        .isEqualTo(new RegistrationResult.AlreadyExists());
    assertThat(accounts.saved.get("hanako").displayName()).isEqualTo("架空 花子");
  }

  @Test
  @Tag("u7")
  @DisplayName("再設定のあと、前のパスワードは使えず、新しいパスワードで入れる。その人のログイン中の状態は消える（BR36.2、AC5.2.3）")
  void resetsPassword() {
    register("hanako", "架空 花子", password);
    register("taro", "架空 太郎", password);
    String hanakoSession = loggedIn(login("hanako", password)).sessionId();
    String taroSession = loggedIn(login("taro", password)).sessionId();
    String before = accounts.saved.get("hanako").passwordHash();
    String renewed = TestPasswords.random(12);

    assertThat(staffAccess.resetPassword(" hanako ", SecretText.of(renewed), NOON))
        .isEqualTo(new StaffChangeResult.Done(true));

    // 元の文字が保存先に残らないことは、本物の変換の道具を使うコマンドの試験で確かめる
    assertThat(accounts.saved.get("hanako").passwordHash()).isNotEqualTo(before);
    assertThat(login("hanako", password)).isEqualTo(new LoginResult.Rejected());
    assertThat(login("hanako", renewed)).isInstanceOf(LoginResult.LoggedIn.class);
    assertThat(staffAccess.checkSession(hanakoSession, NOON))
        .isEqualTo(new SessionCheck.NotLoggedIn());
    assertThat(staffAccess.checkSession(taroSession, NOON)).isInstanceOf(SessionCheck.Active.class);
  }

  @Test
  @Tag("u7")
  @DisplayName("利用を止めた人の再設定は、利用の状態を変えず、止めたままと答える（BR36.2）")
  void resetKeepsStoppedStaffStopped() {
    register("hanako", "架空 花子", password);
    accounts.deactivate("hanako");
    String renewed = TestPasswords.random(12);

    assertThat(staffAccess.resetPassword("hanako", SecretText.of(renewed), NOON))
        .isEqualTo(new StaffChangeResult.Done(false));

    assertThat(accounts.saved.get("hanako").active()).isFalse();
    assertThat(login("hanako", renewed)).isEqualTo(new LoginResult.Rejected());
  }

  @Test
  @Tag("u7")
  @DisplayName("ない名前の再設定は NotFound、短いか空のパスワードは InvalidInput で、何も変えない（BR36.2）")
  void refusesResetOfUnknownOrShort() {
    register("hanako", "架空 花子", password);
    StaffAccount before = accounts.saved.get("hanako");

    assertThat(staffAccess.resetPassword("ghost", SecretText.of(TestPasswords.random(12)), NOON))
        .isEqualTo(new StaffChangeResult.NotFound());
    assertThat(staffAccess.resetPassword("hanako", SecretText.of(TestPasswords.random(11)), NOON))
        .isEqualTo(
            new StaffChangeResult.InvalidInput(List.of(FieldError.tooShort("password", 12))));
    assertThat(staffAccess.resetPassword("hanako", SecretText.of(""), NOON))
        .isEqualTo(new StaffChangeResult.InvalidInput(List.of(FieldError.required("password"))));
    assertThat(accounts.saved).containsOnly(Map.entry("hanako", before));
  }

  @Test
  @Tag("u7")
  @DisplayName("停止のあと、正しいパスワードでも Rejected で、その人のログイン中の状態は消える。何度止めても Done（BR36.3、AC5.2.4）")
  void disablesStaff() {
    register("hanako", "架空 花子", password);
    register("taro", "架空 太郎", password);
    String hanakoSession = loggedIn(login("hanako", password)).sessionId();
    String taroSession = loggedIn(login("taro", password)).sessionId();

    assertThat(staffAccess.disableStaff(" hanako ")).isEqualTo(new StaffChangeResult.Done(false));
    assertThat(staffAccess.disableStaff("hanako")).isEqualTo(new StaffChangeResult.Done(false));

    assertThat(accounts.saved.get("hanako").active()).isFalse();
    assertThat(login("hanako", password)).isEqualTo(new LoginResult.Rejected());
    assertThat(sessions.saved.values()).extracting(StaffSession::loginName).containsOnly("taro");
    assertThat(staffAccess.checkSession(taroSession, NOON)).isInstanceOf(SessionCheck.Active.class);
    assertThat(staffAccess.checkSession(hanakoSession, NOON))
        .isEqualTo(new SessionCheck.NotLoggedIn());
  }

  @Test
  @Tag("u7")
  @DisplayName("ない名前の停止は NotFound で、何も変えない（BR36.3）")
  void refusesDisableOfUnknown() {
    register("hanako", "架空 花子", password);
    StaffAccount before = accounts.saved.get("hanako");

    assertThat(staffAccess.disableStaff("ghost")).isEqualTo(new StaffChangeResult.NotFound());
    assertThat(staffAccess.disableStaff(" ")).isEqualTo(new StaffChangeResult.NotFound());
    assertThat(accounts.saved).containsOnly(Map.entry("hanako", before));
  }

  @Test
  @Tag("u7")
  @DisplayName("合っていればログインし、印は変換した形だけで保存する")
  void logsInWithNewSession() {
    register("hanako", "架空 花子", password);

    Session first = loggedIn(login(" hanako ", password));
    Session second = loggedIn(login("hanako", password));

    assertThat(first).isEqualTo(new Session("session-1", "架空 花子", "hanako", NOON.plusMinutes(30)));
    assertThat(second.sessionId()).isNotEqualTo(first.sessionId());
    assertThat(sessions.saved.get("hashed:session-1"))
        .isEqualTo(new StaffSession("hashed:session-1", "hanako", NOON));
  }

  @Test
  @DisplayName("登録のない名前、違うパスワード、利用の停止、大文字違いを、同じ答えで断る")
  void rejectsEveryMismatchAlike() {
    register("hanako", "架空 花子", password);
    accounts.add(new StaffAccount("stopped", "架空 止子", "hash:" + password, false));
    LoginResult rejected = new LoginResult.Rejected();

    assertThat(loggedIn(login("hanako", password))).isNotNull();
    assertThat(login("taro", password)).isEqualTo(rejected);
    assertThat(login("hanako", TestPasswords.random(12))).isEqualTo(rejected);
    assertThat(login("stopped", password)).isEqualTo(rejected);
    assertThat(login("Hanako", password)).isEqualTo(rejected);
    assertThat(login(null, null)).isEqualTo(rejected);
    assertThat(sessions.saved).hasSize(1);
  }

  @Test
  @DisplayName("登録のない名前でも、照らし合わせの計算を同じ回数だけ行う")
  void computesEvenForUnknownName() {
    register("hanako", "架空 花子", password);
    hasher.compared.clear();

    login("hanako", TestPasswords.random(12));
    login("taro", password);

    assertThat(hasher.compared).hasSize(2);
    assertThat(hasher.compared.get(1)).startsWith("hash:").isNotEqualTo("hash:" + password);
  }

  @Test
  @Tag("u7")
  @DisplayName("ログイン中なら、確かめるたびに最後に操作した日時を進める")
  void checkAdvancesLastOperatedAt() {
    register("hanako", "架空 花子", password);
    String sessionId = loggedIn(login("hanako", password)).sessionId();

    SessionCheck check = staffAccess.checkSession(sessionId, NOON.plusMinutes(10));

    assertThat(check)
        .isEqualTo(
            new SessionCheck.Active(
                new Session(sessionId, "架空 花子", "hanako", NOON.plusMinutes(40))));
    assertThat(sessions.saved.get("hashed:" + sessionId).lastOperatedAt())
        .isEqualTo(NOON.plusMinutes(10));
  }

  @Test
  @DisplayName("ログアウトした印と、知らない印は使えない。2 回ログアウトしても同じに終わる")
  void loggedOutSessionIsNotActive() {
    register("hanako", "架空 花子", password);
    String sessionId = loggedIn(login("hanako", password)).sessionId();
    assertThat(staffAccess.checkSession(sessionId, NOON)).isInstanceOf(SessionCheck.Active.class);

    staffAccess.logout(sessionId);
    staffAccess.logout(sessionId);

    SessionCheck notLoggedIn = new SessionCheck.NotLoggedIn();
    assertThat(staffAccess.checkSession(sessionId, NOON)).isEqualTo(notLoggedIn);
    assertThat(staffAccess.checkSession("知らない印", NOON)).isEqualTo(notLoggedIn);
    assertThat(staffAccess.checkSession(null, NOON)).isEqualTo(notLoggedIn);
  }

  @Test
  @DisplayName("起動のときの片付けで、全員がログアウトになる")
  void endsAllSessions() {
    register("hanako", "架空 花子", password);
    String sessionId = loggedIn(login("hanako", password)).sessionId();

    staffAccess.endAllSessions();

    assertThat(staffAccess.checkSession(sessionId, NOON))
        .isInstanceOf(SessionCheck.NotLoggedIn.class);
  }

  @Test
  @Tag("u7")
  @DisplayName("パスワード、変換した値、印は、文字にしても中身が出ない")
  void secretsAreNeverPrinted() {
    StaffAccount account = new StaffAccount("hanako", "架空 花子", "hash-value", true);

    assertThat(SecretText.of(password).toString()).doesNotContain(password);
    assertThat(account.toString()).doesNotContain("hash-value", "hanako");
    assertThat(new Session("session-1", "架空 花子", "hanako", NOON.plusMinutes(30)).toString())
        .doesNotContain("session-1", "hanako");
  }

  @Test
  @Tag("u7")
  @DisplayName("4 回誤ったあとの 5 回目は断り、止めている間は正しいパスワードでも止め、15 分たつとログインできる")
  void suspendsAfterFiveFailures() {
    register("hana", "架空 花", password);
    String wrong = TestPasswords.random(12);
    OffsetDateTime fifth = at("10:00:00");

    for (int minute = 56; minute <= 59; minute++) {
      assertThat(loginAt("hana", wrong, at("09:" + minute + ":00")))
          .isEqualTo(new LoginResult.Rejected());
    }
    assertThat(loginAt("hana", wrong, fifth)).isEqualTo(new LoginResult.Rejected());
    assertThat(loginAt("hana", password, at("10:14:00"))).isEqualTo(new LoginResult.Suspended());
    assertThat(loginAt("hana", password, at("10:14:59"))).isEqualTo(new LoginResult.Suspended());

    assertThat(loginAt("hana", password, at("10:15:00"))).isInstanceOf(LoginResult.LoggedIn.class);
  }

  @Test
  @Tag("u7")
  @DisplayName("止めている間の試みは数えず、止める時間を延ばさない。5 回目より前の時刻を持つ試みも止める")
  void neverExtendsSuspension() {
    register("hana", "架空 花", password);
    String wrong = TestPasswords.random(12);
    failFiveTimes("hana", wrong, at("10:00:00"));

    assertThat(loginAt("hana", wrong, at("10:10:00"))).isEqualTo(new LoginResult.Suspended());
    assertThat(loginAt("hana", password, at("09:59:59"))).isEqualTo(new LoginResult.Suspended());

    assertThat(loginAt("hana", password, at("10:15:00"))).isInstanceOf(LoginResult.LoggedIn.class);
  }

  @Test
  @Tag("u7")
  @DisplayName("止めている名前は、パスワードを確かめずに止める")
  void suspendedNameSkipsPasswordCheck() {
    register("hana", "架空 花", password);
    failFiveTimes("hana", TestPasswords.random(12), at("10:00:00"));
    hasher.compared.clear();

    assertThat(loginAt("hana", password, at("10:05:00"))).isEqualTo(new LoginResult.Suspended());

    assertThat(hasher.compared).isEmpty();
  }

  @Test
  @Tag("u7")
  @DisplayName("成功すると失敗の数が 0 に戻り、そのあとは 4 回誤ってもログインできる")
  void successClearsFailures() {
    register("hana", "架空 花", password);
    String wrong = TestPasswords.random(12);
    for (int i = 0; i < 4; i++) {
      loginAt("hana", wrong, at("10:00:00"));
    }
    assertThat(loginAt("hana", password, at("10:01:00"))).isInstanceOf(LoginResult.LoggedIn.class);

    for (int i = 0; i < 4; i++) {
      assertThat(loginAt("hana", wrong, at("10:02:00"))).isEqualTo(new LoginResult.Rejected());
    }

    assertThat(loginAt("hana", password, at("10:03:00"))).isInstanceOf(LoginResult.LoggedIn.class);
  }

  @Test
  @Tag("u7")
  @DisplayName("登録のない名前、利用を止めた人、パスワードの誤りは、どれも同じに断り、どれも数える")
  void countsEveryKindOfRejection() {
    register("hana", "架空 花", password);
    accounts.add(new StaffAccount("stopped", "架空 止子", "hash:" + password, false));
    OffsetDateTime ten = at("10:00:00");

    for (String name : List.of("nobody", "stopped", "hana")) {
      String secret = name.equals("hana") ? TestPasswords.random(12) : password;
      for (int i = 0; i < 5; i++) {
        assertThat(loginAt(name, secret, ten)).isEqualTo(new LoginResult.Rejected());
      }
      assertThat(loginAt(name, secret, ten.plusMinutes(1))).isEqualTo(new LoginResult.Suspended());
    }
  }

  @Test
  @Tag("u7")
  @DisplayName("空のログイン名は数えずに断る")
  void blankNameIsNotCounted() {
    for (int i = 0; i < 6; i++) {
      assertThat(loginAt("  ", password, at("10:00:00"))).isEqualTo(new LoginResult.Rejected());
    }
  }

  @Test
  @Tag("u7")
  @DisplayName("4 回誤ったあと同時に 20 回誤ると、断りが 1 回で止めが 19 回。続く正しい 20 回も、すべて止める")
  void countsConcurrentAttemptsOnce() throws Exception {
    register("hana", "架空 花", password);
    String wrong = TestPasswords.random(12);
    for (int i = 0; i < 4; i++) {
      loginAt("hana", wrong, at("10:00:00"));
    }

    List<LoginResult> wrongResults = loginTogether("hana", wrong, at("10:01:00"));
    List<LoginResult> rightResults = loginTogether("hana", password, at("10:02:00"));

    assertThat(wrongResults)
        .filteredOn(result -> result instanceof LoginResult.Rejected)
        .hasSize(1);
    assertThat(wrongResults)
        .filteredOn(result -> result instanceof LoginResult.Suspended)
        .hasSize(19);
    assertThat(rightResults)
        .hasSize(20)
        .allMatch(result -> result instanceof LoginResult.Suspended);
    assertThat(sessions.saved).isEmpty();
  }

  @Test
  @Tag("u7")
  @DisplayName("成功すると、24 時間操作のない行を消し、新しい行を作り、終わる時刻を返す")
  void successRemovesStaleSessions() {
    register("hana", "架空 花", password);
    sessions.add(new StaffSession("day-old", "hana", NOON.minusHours(24)));
    sessions.add(new StaffSession("recent", "hana", NOON.minusHours(24).plusSeconds(1)));

    Session session = loggedIn(login("hana", password));

    assertThat(sessions.saved).containsOnlyKeys("recent", "hashed:" + session.sessionId());
    assertThat(session.expiresAt()).isEqualTo(NOON.plusMinutes(30));
  }

  @Test
  @Tag("u7")
  @DisplayName("止めていない名前で入れ物が埋まると、最後の失敗がいちばん古い名前を捨てて数える")
  void evictsOldestWhenFull() {
    StaffAccess small = staffAccessWith(new LoginFailures(2));
    String wrong = TestPasswords.random(12);
    for (int i = 0; i < 4; i++) {
      small.login("oldest", SecretText.of(wrong), at("10:00:00"));
    }
    small.login("newer", SecretText.of(wrong), at("10:01:00"));

    assertThat(small.login("fresh", SecretText.of(wrong), at("10:02:00")))
        .isEqualTo(new LoginResult.Rejected());

    // 捨てた名前は 1 回目から数え直すので、捨てていなければ止まる 6 回目の試みも断るだけになる
    small.login("oldest", SecretText.of(wrong), at("10:03:00"));
    assertThat(small.login("oldest", SecretText.of(wrong), at("10:04:00")))
        .isEqualTo(new LoginResult.Rejected());
  }

  @Test
  @Tag("u7")
  @DisplayName("止めている名前で入れ物が埋まると、新しい名前はパスワードを確かめずに止める")
  void suspendsNewNamesWhenFullOfSuspended() {
    register("hana", "架空 花", password);
    StaffAccess small = staffAccessWith(new LoginFailures(1));
    for (int i = 0; i < 5; i++) {
      small.login("nobody", SecretText.of(password), at("10:00:00"));
    }
    hasher.compared.clear();

    assertThat(small.login("hana", SecretText.of(password), at("10:01:00")))
        .isEqualTo(new LoginResult.Suspended());
    assertThat(hasher.compared).isEmpty();
  }

  @Test
  @Tag("u7")
  @DisplayName("最後の操作から 30 分たつと使えなくなり、行が消え、次の確かめはログインしていない扱い")
  void expiresThirtyMinutesAfterLastOperation() {
    register("hana", "架空 花", password);
    String sessionId = loggedIn(login("hana", password)).sessionId();

    assertThat(staffAccess.checkSession(sessionId, NOON.plusMinutes(30)))
        .isEqualTo(new SessionCheck.Expired());

    assertThat(sessions.saved).isEmpty();
    assertThat(staffAccess.checkSession(sessionId, NOON.plusMinutes(30)))
        .isEqualTo(new SessionCheck.NotLoggedIn());
  }

  @Test
  @Tag("u7")
  @DisplayName("30 分より前の確かめは、終わる時刻を延ばす。延ばしたあとは、最初の 30 分を過ぎても使える")
  void extendsBeforeThirtyMinutes() {
    register("hana", "架空 花", password);
    String sessionId = loggedIn(login("hana", password)).sessionId();
    OffsetDateTime justBefore = NOON.plusMinutes(29).plusSeconds(59);

    SessionCheck first = staffAccess.checkSession(sessionId, justBefore);
    SessionCheck second = staffAccess.checkSession(sessionId, NOON.plusMinutes(50));

    assertThat(first)
        .isEqualTo(
            new SessionCheck.Active(
                new Session(sessionId, "架空 花", "hana", justBefore.plusMinutes(30))));
    assertThat(second).isInstanceOf(SessionCheck.Active.class);
    assertThat(sessions.saved.get("hashed:" + sessionId).lastOperatedAt())
        .isEqualTo(NOON.plusMinutes(50));
  }

  @Test
  @Tag("u7")
  @DisplayName("利用を止めた人と、見つからないスタッフの行は、ログインしていない扱いにして消す")
  void dropsSessionsOfStoppedOrMissingStaff() {
    register("hana", "架空 花", password);
    String sessionId = loggedIn(login("hana", password)).sessionId();
    sessions.add(new StaffSession("hashed:ghost", "ghost", NOON));
    accounts.deactivate("hana");

    assertThat(staffAccess.checkSession(sessionId, NOON.plusMinutes(1)))
        .isEqualTo(new SessionCheck.NotLoggedIn());
    assertThat(staffAccess.checkSession("ghost", NOON.plusMinutes(1)))
        .isEqualTo(new SessionCheck.NotLoggedIn());

    assertThat(sessions.saved).isEmpty();
  }

  @Test
  @Tag("u7")
  @DisplayName("延ばさない確かめは、残りの時間を返し、最後に操作した日時を変えない")
  void checksExpiryWithoutExtending() {
    register("hana", "架空 花", password);
    String sessionId = loggedIn(login("hana", password)).sessionId();

    assertThat(staffAccess.checkExpiry(sessionId, NOON.plusMinutes(10)))
        .isEqualTo(new ExpiryCheck.Active(Duration.ofMinutes(20)));
    assertThat(staffAccess.checkExpiry(sessionId, NOON.plusMinutes(29).plusSeconds(59)))
        .isEqualTo(new ExpiryCheck.Active(Duration.ofSeconds(1)));

    assertThat(sessions.saved.get("hashed:" + sessionId).lastOperatedAt()).isEqualTo(NOON);
  }

  @Test
  @Tag("u7")
  @DisplayName("延ばさない確かめは、30 分を過ぎた行と利用を止めた人の行を、同じ答えで終わらせて消す")
  void endsExpiredAndStoppedAlike() {
    register("hana", "架空 花", password);
    accounts.add(new StaffAccount("taro", "架空 太郎", "hash:" + password, true));
    String expired = loggedIn(login("hana", password)).sessionId();
    String stopped = loggedIn(login("taro", password)).sessionId();
    accounts.deactivate("taro");

    assertThat(staffAccess.checkExpiry(expired, NOON.plusMinutes(30)))
        .isEqualTo(new ExpiryCheck.Ended());
    assertThat(staffAccess.checkExpiry(stopped, NOON.plusMinutes(1)))
        .isEqualTo(new ExpiryCheck.Ended());

    assertThat(sessions.saved).isEmpty();
  }

  @Test
  @Tag("u7")
  @DisplayName("延ばさない確かめは、印がないか知らない印なら、ログインしていない扱い")
  void expiryOfUnknownSessionIsNotLoggedIn() {
    assertThat(staffAccess.checkExpiry(null, NOON)).isEqualTo(new ExpiryCheck.NotLoggedIn());
    assertThat(staffAccess.checkExpiry("知らない印", NOON)).isEqualTo(new ExpiryCheck.NotLoggedIn());
  }

  @Test
  @Tag("u7")
  @DisplayName("止め始めた 5 回目と、止めている名前への試みを、1 行ずつ記録する")
  void logsSuspension() {
    register("hana", "架空 花", password);
    List<String> lines = listen();

    failFiveTimes("hana", TestPasswords.random(12), at("10:00:00"));
    loginAt("hana", password, at("10:01:00"));

    assertThat(lines).containsExactly("op=login kind=suspendedStarted", "op=login kind=suspended");
  }

  @Test
  @Tag("u7")
  @DisplayName("入れ物が上限に届いたときは、捨てたときも、止めたときも、1 行ずつ記録する")
  void logsFullFailures() {
    StaffAccess small = staffAccessWith(new LoginFailures(1));
    String wrong = TestPasswords.random(12);
    small.login("first", SecretText.of(wrong), at("10:00:00"));
    List<String> lines = listen();

    small.login("second", SecretText.of(wrong), at("10:01:00"));
    for (int i = 0; i < 4; i++) {
      small.login("second", SecretText.of(wrong), at("10:01:00"));
    }
    small.login("third", SecretText.of(wrong), at("10:02:00"));

    assertThat(lines)
        .containsExactly(
            "op=login kind=failuresFull",
            "op=login kind=suspendedStarted",
            "op=login kind=failuresFull");
  }

  @Test
  @Tag("u7")
  @DisplayName("30 分の時間切れは、入り口の確かめと延ばさない確かめで 1 行ずつ記録し、利用の停止と見つからないスタッフでは記録しない")
  void logsOnlyTimeouts() {
    register("hana", "架空 花", password);
    accounts.add(new StaffAccount("taro", "架空 太郎", "hash:" + password, true));
    String first = loggedIn(login("hana", password)).sessionId();
    String second = loggedIn(login("hana", password)).sessionId();
    String stopped = loggedIn(login("taro", password)).sessionId();
    sessions.add(new StaffSession("hashed:ghost", "ghost", NOON));
    accounts.deactivate("taro");
    List<String> lines = listen();

    staffAccess.checkSession(first, NOON.plusMinutes(30));
    staffAccess.checkExpiry(second, NOON.plusMinutes(30));
    staffAccess.checkSession(stopped, NOON.plusMinutes(1));
    staffAccess.checkExpiry("ghost", NOON.plusMinutes(1));

    assertThat(lines).containsExactly("op=checkSession kind=expired", "op=checkExpiry kind=ended");
  }

  @Test
  @Tag("u7")
  @DisplayName("目印の名前、パスワード、印は、どの記録にも出ない")
  void neverLogsMarkers() {
    String marker = "MARK-" + TestPasswords.random(12);
    register("mark-hana", "架空 目印", marker);
    List<String> lines = listen();

    String sessionId = loggedIn(login("mark-hana", marker)).sessionId();
    staffAccess.checkSession(sessionId, NOON.plusMinutes(30));
    failFiveTimes("mark-hana", TestPasswords.random(12), at("13:00:00"));
    loginAt("mark-hana", marker, at("13:01:00"));

    assertThat(lines).isNotEmpty();
    assertThat(String.join("\n", lines)).doesNotContain("mark-hana", marker, sessionId, "hashed:");
  }

  /** 動作の記録を、この試験の間だけ集める。 */
  private List<String> listen() {
    ListAppender<ILoggingEvent> appender = new ListAppender<>();
    appender.start();
    logger.addAppender(appender);
    appenders.add(appender);
    return new FormattedLines(appender);
  }

  @AfterEach
  void stopListening() {
    appenders.forEach(logger::detachAppender);
  }

  private void failFiveTimes(String loginName, String wrong, OffsetDateTime fifth) {
    for (int i = 4; i >= 0; i--) {
      assertThat(loginAt(loginName, wrong, fifth.minusMinutes(i)))
          .isEqualTo(new LoginResult.Rejected());
    }
  }

  private List<LoginResult> loginTogether(String loginName, String secret, OffsetDateTime now)
      throws Exception {
    int attempts = 20;
    CountDownLatch start = new CountDownLatch(1);
    try (ExecutorService threads = Executors.newFixedThreadPool(attempts)) {
      List<Future<LoginResult>> results = new ArrayList<>();
      for (int i = 0; i < attempts; i++) {
        results.add(
            threads.submit(() -> {
              start.await();
              return staffAccess.login(loginName, SecretText.of(secret), now);
            }));
      }
      start.countDown();
      List<LoginResult> answers = new ArrayList<>();
      for (Future<LoginResult> result : results) {
        answers.add(result.get(10, TimeUnit.SECONDS));
      }
      return answers;
    }
  }

  private LoginResult loginAt(String loginName, String secret, OffsetDateTime now) {
    return staffAccess.login(loginName, SecretText.of(secret), now);
  }

  private static OffsetDateTime at(String time) {
    return OffsetDateTime.parse("2026-12-19T" + time + "+09:00");
  }

  private StaffAccess staffAccessWith(LoginFailures failures) {
    return new StaffAccess(
        accounts,
        sessions,
        hasher,
        new CountingSessionIds(),
        failures,
        new NoTransactions(),
        new OperationLog());
  }

  private RegistrationResult register(String loginName, String displayName, String secret) {
    return staffAccess.registerStaff(loginName, displayName, SecretText.of(secret), NOON);
  }

  private LoginResult login(String loginName, String secret) {
    return staffAccess.login(loginName, SecretText.of(secret), NOON);
  }

  private static Session loggedIn(LoginResult result) {
    assertThat(result).isInstanceOf(LoginResult.LoggedIn.class);
    return ((LoginResult.LoggedIn) result).session();
  }

  private static final class MemoryAccounts implements StaffAccountRepository {
    private final Map<String, StaffAccount> saved = new HashMap<>();

    /** 真なら、探しても見つからないことにする。探したあとに別の登録が先に入ったときの代わり。 */
    private boolean hideOnFind;

    @Override
    public Optional<StaffAccount> find(String loginName) {
      return hideOnFind ? Optional.empty() : Optional.ofNullable(saved.get(loginName));
    }

    @Override
    public void add(StaffAccount account) {
      if (saved.containsKey(account.loginName())) {
        // 本物の保存先と同じく、主キーの重なりは DuplicateKeyException になる
        throw new DuplicateKeyException("重なり");
      }
      saved.put(account.loginName(), account);
    }

    @Override
    public int updatePassword(String loginName, String passwordHash) {
      return replace(
          loginName,
          account ->
              new StaffAccount(
                  account.loginName(), account.displayName(), passwordHash, account.active()));
    }

    @Override
    public int deactivate(String loginName) {
      return replace(
          loginName,
          account ->
              new StaffAccount(
                  account.loginName(), account.displayName(), account.passwordHash(), false));
    }

    private int replace(String loginName, UnaryOperator<StaffAccount> change) {
      return saved.computeIfPresent(loginName, (_, account) -> change.apply(account)) == null
          ? 0
          : 1;
    }
  }

  private static final class MemorySessions implements StaffSessionRepository {
    private final Map<String, StaffSession> saved = new HashMap<>();

    @Override
    public Optional<StaffSession> find(String sessionHash) {
      return Optional.ofNullable(saved.get(sessionHash));
    }

    @Override
    public void add(StaffSession session) {
      saved.put(session.sessionHash(), session);
    }

    @Override
    public void updateLastOperatedAt(String sessionHash, OffsetDateTime lastOperatedAt) {
      saved.computeIfPresent(
          sessionHash,
          (hash, session) -> new StaffSession(hash, session.loginName(), lastOperatedAt));
    }

    @Override
    public void delete(String sessionHash) {
      saved.remove(sessionHash);
    }

    @Override
    public void deleteAll() {
      saved.clear();
    }

    @Override
    public int deleteOlderThan(OffsetDateTime threshold) {
      return removeIf(session -> !session.lastOperatedAt().isAfter(threshold));
    }

    @Override
    public int deleteByLoginName(String loginName) {
      return removeIf(session -> session.loginName().equals(loginName));
    }

    private int removeIf(Predicate<StaffSession> condition) {
      int before = saved.size();
      saved.values().removeIf(condition);
      return before - saved.size();
    }
  }

  /** 保存のひとまとまりを持たない、メモリーの保存先のための代わり。 */
  private static final class NoTransactions implements PlatformTransactionManager {
    @Override
    public TransactionStatus getTransaction(TransactionDefinition definition) {
      return new SimpleTransactionStatus();
    }

    @Override
    public void commit(TransactionStatus status) {
      // メモリーの保存先は、書いた時点で決まる
    }

    @Override
    public void rollback(TransactionStatus status) {
      // メモリーの保存先は、戻さない。戻すことの確かめは、データベースの試験で行う
    }
  }

  /** 集めた記録の文を、読むたびに今の中身で見せる。 */
  private static final class FormattedLines extends AbstractList<String> {
    private final ListAppender<ILoggingEvent> appender;

    private FormattedLines(ListAppender<ILoggingEvent> appender) {
      this.appender = appender;
    }

    @Override
    public String get(int index) {
      return appender.list.get(index).getFormattedMessage();
    }

    @Override
    public int size() {
      return appender.list.size();
    }
  }

  /** 照らし合わせた相手を残す、簡単な代わり。 */
  private static final class RecordingHasher implements PasswordHasher {
    // 同時の試みの試験で、別の処理から呼ばれる
    private final List<String> compared = Collections.synchronizedList(new ArrayList<>());

    @Override
    public String hash(SecretText secret) {
      return "hash:" + secret.reveal();
    }

    @Override
    public boolean matches(SecretText secret, String passwordHash) {
      compared.add(passwordHash);
      return passwordHash.equals("hash:" + secret.reveal());
    }
  }

  private static final class CountingSessionIds implements SessionIds {
    private int created;

    @Override
    public String create() {
      // 最初の 1 つは、見せかけの値を作るのに使われる
      String id = created == 0 ? "見せかけ" : "session-" + created;
      created++;
      return id;
    }

    @Override
    public String hash(String sessionId) {
      return "hashed:" + sessionId;
    }
  }
}
