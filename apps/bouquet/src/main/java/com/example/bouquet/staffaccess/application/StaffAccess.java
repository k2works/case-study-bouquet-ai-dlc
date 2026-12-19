package com.example.bouquet.staffaccess.application;

import com.example.bouquet.shared.FieldError;
import com.example.bouquet.shared.SecretText;
import com.example.bouquet.staffaccess.domain.PasswordHasher;
import com.example.bouquet.staffaccess.domain.SessionIds;
import com.example.bouquet.staffaccess.domain.StaffAccount;
import com.example.bouquet.staffaccess.domain.StaffAccountRepository;
import com.example.bouquet.staffaccess.domain.StaffRegistration;
import com.example.bouquet.staffaccess.domain.StaffSession;
import com.example.bouquet.staffaccess.domain.StaffSessionRepository;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * スタッフの登録と、ログインの確かめ（CT9）。
 *
 * <p>パスワードの計算には時間がかかる。保存先とのつなぎを持ったまま計算しないように、ひとまとまりの保存を始めず、読む、計算する、書く、を分ける（SD2）。 どの操作も、書き込みは 1
 * 回だけなので、途中までの保存は残らない。
 */
@Service
public class StaffAccess {

  private final StaffAccountRepository accounts;
  private final StaffSessionRepository sessions;
  private final PasswordHasher passwordHasher;
  private final SessionIds sessionIds;

  /** 登録のない名前のときに照らし合わせる、見せかけの値。 */
  private final String decoyHash;

  /** 保存先と、変換の道具を受け取る。 */
  public StaffAccess(
      StaffAccountRepository accounts,
      StaffSessionRepository sessions,
      PasswordHasher passwordHasher,
      SessionIds sessionIds) {
    this.accounts = accounts;
    this.sessions = sessions;
    this.passwordHasher = passwordHasher;
    this.sessionIds = sessionIds;
    this.decoyHash = passwordHasher.hash(SecretText.of(sessionIds.create()));
  }

  /** ログインする。合わないときは、どちらが違うかを返さない（BR8.2）。 */
  public LoginResult login(String loginName, SecretText password, OffsetDateTime now) {
    Optional<StaffAccount> account = accounts.find(StaffRegistration.normalize(loginName));
    // 登録のない名前でも同じ計算をして、かかる時間で見分けられないようにする
    boolean matches =
        passwordHasher.matches(password, account.map(StaffAccount::passwordHash).orElse(decoyHash));
    if (!matches || !account.map(StaffAccount::active).orElse(false)) {
      return new LoginResult.Rejected();
    }
    String sessionId = sessionIds.create();
    StaffAccount staff = account.get();
    sessions.add(new StaffSession(sessionIds.hash(sessionId), staff.loginName(), now));
    return new LoginResult.LoggedIn(new Session(sessionId, staff.displayName()));
  }

  /** ログイン中かを確かめる。ログイン中なら、最後に操作した日時を進める（BR8.7）。 */
  public SessionCheck checkSession(String sessionId, OffsetDateTime now) {
    if (sessionId == null) {
      return new SessionCheck.NotLoggedIn();
    }
    String sessionHash = sessionIds.hash(sessionId);
    Optional<StaffAccount> staff =
        sessions.find(sessionHash).map(StaffSession::loginName).flatMap(accounts::find);
    if (staff.isEmpty()) {
      return new SessionCheck.NotLoggedIn();
    }
    sessions.updateLastOperatedAt(sessionHash, now);
    return new SessionCheck.Active(new Session(sessionId, staff.get().displayName()));
  }

  /** ログアウトする。すでにログアウトしていても、同じに終わる（BR8.3）。 */
  public void logout(String sessionId) {
    if (sessionId != null) {
      sessions.delete(sessionIds.hash(sessionId));
    }
  }

  /** スタッフを登録する。同じログイン名があれば、何も変えずに例外にする（BR8.4）。 */
  public RegistrationResult registerStaff(
      String loginName, String displayName, SecretText password, OffsetDateTime now) {
    StaffRegistration registration = new StaffRegistration(loginName, displayName, password);
    List<FieldError> errors = registration.errors();
    if (!errors.isEmpty()) {
      return new RegistrationResult.InvalidInput(errors);
    }
    accounts.add(
        new StaffAccount(
            registration.loginName(),
            registration.displayName(),
            passwordHasher.hash(password),
            true));
    return new RegistrationResult.Registered();
  }

  /** 全員をログアウトさせる。アプリの起動のときに使う（SD3）。 */
  public void endAllSessions() {
    sessions.deleteAll();
  }
}
