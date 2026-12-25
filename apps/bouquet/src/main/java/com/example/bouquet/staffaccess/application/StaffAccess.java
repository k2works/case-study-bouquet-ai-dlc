package com.example.bouquet.staffaccess.application;

import com.example.bouquet.shared.FieldError;
import com.example.bouquet.shared.SecretText;
import com.example.bouquet.shared.operationlog.OperationLog;
import com.example.bouquet.staffaccess.domain.PasswordHasher;
import com.example.bouquet.staffaccess.domain.SessionIds;
import com.example.bouquet.staffaccess.domain.SessionTimeout;
import com.example.bouquet.staffaccess.domain.StaffAccount;
import com.example.bouquet.staffaccess.domain.StaffAccountRepository;
import com.example.bouquet.staffaccess.domain.StaffRegistration;
import com.example.bouquet.staffaccess.domain.StaffSession;
import com.example.bouquet.staffaccess.domain.StaffSessionRepository;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * スタッフの登録と、ログインの確かめ（CT9）。
 *
 * <p>パスワードの計算には時間がかかる。保存先とのつなぎを持ったまま計算しないように、読む、計算する、書く、を分ける（SD2）。ログインの書き込み（24 時間の片付けと作成）は、計算のあとで 1
 * つのひとまとまりにする（RD50）。
 */
@Service
public class StaffAccess {

  private final StaffAccountRepository accounts;
  private final StaffSessionRepository sessions;
  private final PasswordHasher passwordHasher;
  private final SessionIds sessionIds;
  private final LoginFailures failures;
  private final TransactionTemplate transactions;
  private final OperationLog operationLog;

  /** 登録のない名前のときに照らし合わせる、見せかけの値。 */
  private final String decoyHash;

  /** 保存先、変換の道具、失敗の数の入れ物、保存のひとまとまりの仕組み、記録を受け取る。 */
  StaffAccess(
      StaffAccountRepository accounts,
      StaffSessionRepository sessions,
      PasswordHasher passwordHasher,
      SessionIds sessionIds,
      LoginFailures failures,
      PlatformTransactionManager transactionManager,
      OperationLog operationLog) {
    this.accounts = accounts;
    this.sessions = sessions;
    this.passwordHasher = passwordHasher;
    this.sessionIds = sessionIds;
    this.failures = failures;
    this.transactions = new TransactionTemplate(transactionManager);
    this.operationLog = operationLog;
    this.decoyHash = passwordHasher.hash(SecretText.of(sessionIds.create()));
  }

  /**
   * ログインする。合わないときは、どちらが違うかを返さない（BR8.2）。同じ名前で 5 回続けて誤ると、15 分止める（BR33.1 から BR33.5）。
   *
   * <p>パスワードの計算は区切りの外で行い、区切りの中では、止めているかの見直しと、数えるか書き込むかだけを行う。書き込みは、片付けと作成を 1
   * つのひとまとまりにする。ひとまとまりが失敗したときは、失敗の数を変えずに例外を返す（RD50）。
   */
  public LoginResult login(String loginName, SecretText password, OffsetDateTime now) {
    String normalized = StaffRegistration.normalize(loginName);
    if (normalized.isEmpty()) {
      return new LoginResult.Rejected();
    }
    LoginNameKey key = failures.keyOf(normalized);
    failures.sweep(now);
    if (failures.suspends(key, now)) {
      return suspended();
    }
    if (!hasRoom(key, now)) {
      return new LoginResult.Suspended();
    }
    Optional<StaffAccount> account = accounts.find(normalized);
    // 登録のない名前でも同じ計算をして、かかる時間で見分けられないようにする
    boolean matches =
        passwordHasher.matches(password, account.map(StaffAccount::passwordHash).orElse(decoyHash));
    Optional<StaffAccount> accepted = account.filter(staff -> matches && staff.active());
    return failures.withinLock(key, () -> decide(key, accepted, now));
  }

  /** 名前ごとの区切りの中で、止めているかを見直してから、数えるかログインする。 */
  private LoginResult decide(
      LoginNameKey key, Optional<StaffAccount> accepted, OffsetDateTime now) {
    if (failures.suspends(key, now)) {
      return suspended();
    }
    if (accepted.isEmpty()) {
      if (failures.count(key, now).reachedLimit()) {
        operationLog.suspensionStarted();
      }
      return new LoginResult.Rejected();
    }
    LoginResult loggedIn = transactions.execute(_ -> startSession(accepted.get(), now));
    failures.clear(key);
    return loggedIn;
  }

  private LoginResult suspended() {
    operationLog.suspendedLogin();
    return new LoginResult.Suspended();
  }

  /** 失敗の数の入れ物に、この名前を数える場所があるか。上限に届いたことは記録する（SC17）。 */
  private boolean hasRoom(LoginNameKey key, OffsetDateTime now) {
    LoginFailures.Room room = failures.makeRoom(key, now);
    if (room != LoginFailures.Room.AVAILABLE) {
      operationLog.failuresFull();
    }
    return room != LoginFailures.Room.FULL;
  }

  /** 24 時間操作のないログイン中の状態を片付け、新しいログイン中の状態を作る（BR34.7）。 */
  private LoginResult startSession(StaffAccount staff, OffsetDateTime now) {
    sessions.deleteOlderThan(SessionTimeout.staleBefore(now));
    String sessionId = sessionIds.create();
    sessions.add(new StaffSession(sessionIds.hash(sessionId), staff.loginName(), now));
    return new LoginResult.LoggedIn(
        new Session(
            sessionId, staff.displayName(), staff.loginName(), SessionTimeout.expiresAt(now)));
  }

  /** ログイン中かを確かめる。ログイン中なら、最後に操作した日時を進める（BR8.7）。 */
  public SessionCheck checkSession(String sessionId, OffsetDateTime now) {
    return switch (look(sessionId, now)) {
      case Lookup.Live live -> {
        sessions.updateLastOperatedAt(live.sessionHash(), now);
        StaffAccount staff = live.staff();
        yield new SessionCheck.Active(
            new Session(
                sessionId, staff.displayName(), staff.loginName(), SessionTimeout.expiresAt(now)));
      }
      case Lookup.TimedOut _ -> {
        operationLog.sessionExpired();
        yield new SessionCheck.Expired();
      }
      case Lookup.Gone _ -> new SessionCheck.NotLoggedIn();
    };
  }

  /** 最後に操作した日時を変えずに、ログイン中かと残りの時間を確かめる（BR34.8）。 */
  public ExpiryCheck checkExpiry(String sessionId, OffsetDateTime now) {
    return switch (look(sessionId, now)) {
      case Lookup.Live live ->
          new ExpiryCheck.Active(SessionTimeout.remaining(live.lastOperatedAt(), now));
      case Lookup.TimedOut _ -> {
        operationLog.expiryEnded();
        yield new ExpiryCheck.Ended();
      }
      case Lookup.Gone gone ->
          gone.dropped() ? new ExpiryCheck.Ended() : new ExpiryCheck.NotLoggedIn();
    };
  }

  /**
   * 印からログイン中の状態を探す。利用を止めた人か見つからないスタッフの行と、30 分を過ぎた行は、ここで消す（BR34.1、BR35.1）。30 分を過ぎた行は、本人の要求か 24
   * 時間の片付けでしか消えない。
   */
  private Lookup look(String sessionId, OffsetDateTime now) {
    if (sessionId == null) {
      return new Lookup.Gone(false);
    }
    String sessionHash = sessionIds.hash(sessionId);
    Optional<StaffSession> row = sessions.find(sessionHash);
    if (row.isEmpty()) {
      return new Lookup.Gone(false);
    }
    Optional<StaffAccount> staff =
        accounts.find(row.get().loginName()).filter(StaffAccount::active);
    if (staff.isEmpty()) {
      sessions.delete(sessionHash);
      return new Lookup.Gone(true);
    }
    OffsetDateTime lastOperatedAt = row.get().lastOperatedAt();
    if (SessionTimeout.isExpired(lastOperatedAt, now)) {
      sessions.delete(sessionHash);
      return new Lookup.TimedOut();
    }
    return new Lookup.Live(sessionHash, staff.get(), lastOperatedAt);
  }

  /** 印で探した結果。 */
  private sealed interface Lookup {

    /** 使えるログイン中の状態。 */
    record Live(String sessionHash, StaffAccount staff, OffsetDateTime lastOperatedAt)
        implements Lookup {}

    /** 30 分を過ぎたので消した。 */
    record TimedOut() implements Lookup {}

    /**
     * 使えない。
     *
     * @param dropped 利用を止めた人か見つからないスタッフの行を消したとき真。印がないか行がないときは偽
     */
    record Gone(boolean dropped) implements Lookup {}
  }

  /** ログアウトする。すでにログアウトしていても、同じに終わる（BR8.3）。 */
  public void logout(String sessionId) {
    if (sessionId != null) {
      sessions.delete(sessionIds.hash(sessionId));
    }
  }

  /**
   * スタッフを登録する。同じログイン名があれば、前のスタッフを変えずに {@link RegistrationResult.AlreadyExists}
   * を返す。同時の登録で保存先が重複を断ったときも同じ（BR8.4、BR36.1）。
   */
  public RegistrationResult registerStaff(
      String loginName, String displayName, SecretText password, OffsetDateTime now) {
    StaffRegistration registration = new StaffRegistration(loginName, displayName, password);
    List<FieldError> errors = registration.errors();
    if (!errors.isEmpty()) {
      return new RegistrationResult.InvalidInput(errors);
    }
    if (accounts.find(registration.loginName()).isPresent()) {
      return new RegistrationResult.AlreadyExists();
    }
    try {
      accounts.add(
          new StaffAccount(
              registration.loginName(),
              registration.displayName(),
              passwordHasher.hash(password),
              true));
    } catch (DuplicateKeyException raced) {
      // 探したあとに、同じ名前の登録が先に入った（BR36.1）
      return new RegistrationResult.AlreadyExists();
    }
    return new RegistrationResult.Registered();
  }

  /** パスワードを再設定し、その人のログイン中の状態をすべて消す（BR36.2、BR35.2）。 */
  public StaffChangeResult resetPassword(
      String loginName, SecretText password, OffsetDateTime now) {
    List<FieldError> errors = StaffRegistration.passwordErrors(password);
    if (!errors.isEmpty()) {
      return new StaffChangeResult.InvalidInput(errors);
    }
    String normalized = StaffRegistration.normalize(loginName);
    Optional<StaffAccount> staff = accounts.find(normalized);
    if (staff.isEmpty()) {
      return new StaffChangeResult.NotFound();
    }
    // 計算はひとまとまりの外で行い、書き換えと削除だけを 1 つにする（NFR3.21）
    String passwordHash = passwordHasher.hash(password);
    boolean active = staff.get().active();
    return transactions.execute(_ -> {
      if (accounts.updatePassword(normalized, passwordHash) == 0) {
        return new StaffChangeResult.NotFound();
      }
      sessions.deleteByLoginName(normalized);
      return new StaffChangeResult.Done(active);
    });
  }

  /** 利用を止め、その人のログイン中の状態をすべて消す。再開の操作は置かない（BR36.3、BR35.2）。 */
  public StaffChangeResult disableStaff(String loginName) {
    String normalized = StaffRegistration.normalize(loginName);
    return transactions.execute(_ -> {
      if (accounts.deactivate(normalized) == 0) {
        return new StaffChangeResult.NotFound();
      }
      sessions.deleteByLoginName(normalized);
      return new StaffChangeResult.Done(false);
    });
  }

  /** 全員をログアウトさせる。アプリの起動のときに使う（SD3）。 */
  public void endAllSessions() {
    sessions.deleteAll();
  }
}
