package com.example.bouquet.staffaccess.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.bouquet.TestPasswords;
import com.example.bouquet.shared.FieldError;
import com.example.bouquet.shared.SecretText;
import com.example.bouquet.staffaccess.domain.PasswordHasher;
import com.example.bouquet.staffaccess.domain.SessionIds;
import com.example.bouquet.staffaccess.domain.StaffAccount;
import com.example.bouquet.staffaccess.domain.StaffAccountRepository;
import com.example.bouquet.staffaccess.domain.StaffSession;
import com.example.bouquet.staffaccess.domain.StaffSessionRepository;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@Tag("u1")
@DisplayName("スタッフの登録とログインの決まり")
class StaffAccessTest {

  private static final OffsetDateTime NOON = OffsetDateTime.parse("2026-12-19T12:00:00+09:00");

  private final MemoryAccounts accounts = new MemoryAccounts();
  private final MemorySessions sessions = new MemorySessions();
  private final RecordingHasher hasher = new RecordingHasher();
  private final StaffAccess staffAccess =
      new StaffAccess(accounts, sessions, hasher, new CountingSessionIds());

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
  @DisplayName("同じログイン名は故障として知らせ、前のスタッフを変えない")
  void duplicateLoginNameIsFault() {
    register("hanako", "架空 花子", password);

    assertThatThrownBy(() -> register("hanako", "別の人", TestPasswords.random(12)))
        .isInstanceOf(IllegalStateException.class);
    assertThat(accounts.saved.get("hanako").displayName()).isEqualTo("架空 花子");
  }

  @Test
  @DisplayName("合っていればログインし、印は変換した形だけで保存する")
  void logsInWithNewSession() {
    register("hanako", "架空 花子", password);

    Session first = loggedIn(login(" hanako ", password));
    Session second = loggedIn(login("hanako", password));

    assertThat(first).isEqualTo(new Session("session-1", "架空 花子"));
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
  @DisplayName("ログイン中なら、確かめるたびに最後に操作した日時を進める")
  void checkAdvancesLastOperatedAt() {
    register("hanako", "架空 花子", password);
    String sessionId = loggedIn(login("hanako", password)).sessionId();

    SessionCheck check = staffAccess.checkSession(sessionId, NOON.plusMinutes(10));

    assertThat(check).isEqualTo(new SessionCheck.Active(new Session(sessionId, "架空 花子")));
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
  @DisplayName("パスワード、変換した値、印は、文字にしても中身が出ない")
  void secretsAreNeverPrinted() {
    StaffAccount account = new StaffAccount("hanako", "架空 花子", "hash-value", true);

    assertThat(SecretText.of(password).toString()).doesNotContain(password);
    assertThat(account.toString()).doesNotContain("hash-value", "hanako");
    assertThat(new Session("session-1", "架空 花子").toString()).doesNotContain("session-1");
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

    @Override
    public Optional<StaffAccount> find(String loginName) {
      return Optional.ofNullable(saved.get(loginName));
    }

    @Override
    public void add(StaffAccount account) {
      if (saved.containsKey(account.loginName())) {
        throw new IllegalStateException("重なり");
      }
      saved.put(account.loginName(), account);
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
  }

  /** 照らし合わせた相手を残す、簡単な代わり。 */
  private static final class RecordingHasher implements PasswordHasher {
    private final List<String> compared = new ArrayList<>();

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
