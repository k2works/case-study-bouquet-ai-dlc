package bouquet.accounts;

import bouquet.operationlog.NewEntry;
import bouquet.operationlog.OperationLog;
import bouquet.shared.Actor;
import bouquet.shared.FieldErrors;
import bouquet.shared.Refusal;
import bouquet.shared.Result;
import bouquet.shared.Secret;
import bouquet.shared.database.ConcurrencyLimit;
import bouquet.shared.database.Transactions;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

/** 担当者とログイン（K2、K9 の changePassword、最初の管理者）。 */
@Service
public class Accounts {
  public static final String LOGIN_FAILED = "login-failed";
  public static final String LOGIN_LOCKED = "login-locked";
  public static final String TEMPORARY_EXPIRED = "temporary-expired";
  public static final String NOT_LOGGED_IN = "not-logged-in";

  /** details は SessionExpiry。 */
  public static final String SESSION_EXPIRED = "session-expired";

  public static final String ACCOUNT_STOPPED = "account-stopped";
  public static final String SERVICE_SUSPENDED = "service-suspended";
  public static final String INVALID_LENGTH = "invalid-length";
  public static final String ADMIN_ONLY = "admin-only";
  public static final String ADMIN_EXISTS = "admin-exists";

  /** 操作がないまま使える時間。 */
  public static final Duration IDLE_LIMIT = StaffSession.IDLE_LIMIT;

  private static final Pattern STAFF_ID = Pattern.compile("[a-z0-9-]{1,20}");
  private static final int MAX_FAILURES = 5;
  private static final Duration LOCK_TIME = Duration.ofMinutes(15);
  private static final Duration TEMPORARY_TIME = Duration.ofHours(24);
  private static final int MIN_PASSWORD = 12;
  private static final int MAX_PASSWORD = 64;

  /** パスワードの確かめが、CPU とつなぎを使い切らないようにする。 */
  private final ConcurrencyLimit passwordChecks = new ConcurrencyLimit(4, Duration.ofSeconds(5));

  private final AccountStore store;
  private final Passwords passwords;
  private final LoginEvents events;
  private final OperationLog operationLog;
  private final Transactions transactions;
  private final Clock clock;

  Accounts(
      AccountStore store,
      Passwords passwords,
      LoginEvents events,
      OperationLog operationLog,
      Transactions transactions,
      Clock clock) {
    this.store = store;
    this.passwords = passwords;
    this.events = events;
    this.operationLog = operationLog;
    this.transactions = transactions;
    this.clock = clock;
  }

  // ---- ログイン ----

  /** ログインする（F3）。失敗の回数は、断るときも残す（BR3.14）。 */
  public Result<LoginGrant> logIn(String staffId, Secret password) {
    return passwordChecks.run(() ->
        transactions.runKeepingChanges(
            Actor.system("log-in"), () -> checkLogin(staffId, password)));
  }

  private Result<LoginGrant> checkLogin(String staffId, Secret password) {
    var found =
        STAFF_ID.matcher(staffId).matches()
            ? store.lockStaff(staffId)
            : Optional.<StaffMember>empty();
    if (found.isEmpty()) {
      passwords.matchNobody(password);
      events.failedByUnknown();
      return Result.refused(LOGIN_FAILED);
    }
    var staff = found.get();
    var now = clock.instant();
    if (staff.isLocked(now)) {
      events.failed(staffId);
      return Result.refused(LOGIN_LOCKED);
    }
    // 停止の時間が過ぎていれば、0 回から数え直す。
    var failures = staff.lockedUntil() == null ? staff.failedCount() : 0;
    if (!passwords.matches(password, staff.passwordProof())) {
      return recordFailure(staffId, failures + 1, now);
    }
    if (staff.lockedUntil() != null) {
      store.updateFailures(staffId, 0, null);
    }
    if (!staff.isActive()) {
      events.failed(staffId);
      return Result.refused(ACCOUNT_STOPPED);
    }
    if (staff.hasExpiredTemporaryPassword(now)) {
      events.failed(staffId);
      return Result.refused(TEMPORARY_EXPIRED);
    }
    store.updateFailures(staffId, 0, null);
    if (passwords.needsUpgrade(staff.passwordProof())) {
      store.upgradeProof(staffId, passwords.prove(password));
    }
    var expired = store.deleteIdleSessionsOf(staffId, now.minus(StaffSession.IDLE_LIMIT));
    events.ended(staffId, LoginEvents.End.EXPIRED, expired);
    events.succeeded(staffId);
    return Result.done(new LoginGrant(startSession(staffId, now), staff.isTemporary()));
  }

  private Result<LoginGrant> recordFailure(String staffId, int failures, Instant now) {
    events.failed(staffId);
    if (failures < MAX_FAILURES) {
      store.updateFailures(staffId, failures, null);
      return Result.refused(LOGIN_FAILED);
    }
    store.updateFailures(staffId, MAX_FAILURES, now.plus(LOCK_TIME));
    events.locked(staffId);
    return Result.refused(LOGIN_LOCKED);
  }

  private Secret startSession(String staffId, Instant now) {
    var token = SessionTokens.create();
    store.insertSession(SessionTokens.hash(token), staffId, now);
    return token;
  }

  /** 操作する担当者を確かめ、ログインの期限を延ばす（F5）。画面の部品は、すべての操作で最初に呼ぶ。 */
  public Result<StaffIdentity> identifyStaff(Secret sessionToken) {
    var hash = SessionTokens.hash(sessionToken);
    return transactions.runKeepingChanges(Actor.system("identify-staff"), () -> checkSession(hash));
  }

  private Result<StaffIdentity> checkSession(String hash) {
    var found = store.findSession(hash);
    if (found.isEmpty()) {
      return Result.refused(NOT_LOGGED_IN);
    }
    var session = found.get();
    var staff = session.staff();
    var now = clock.instant();
    if (session.isIdleExpired(now)) {
      endSession(hash, LoginEvents.End.EXPIRED);
      return Result.refused(SESSION_EXPIRED, SessionExpiry.IDLE);
    }
    if (!staff.isActive()) {
      endSession(hash, LoginEvents.End.STOPPED);
      return Result.refused(ACCOUNT_STOPPED);
    }
    if (staff.hasExpiredTemporaryPassword(now)) {
      endSession(hash, LoginEvents.End.EXPIRED);
      return Result.refused(SESSION_EXPIRED, SessionExpiry.TEMPORARY_PASSWORD);
    }
    if (!store.touchSession(hash, now)) {
      return Result.refused(NOT_LOGGED_IN);
    }
    return Result.done(
        new StaffIdentity(Actor.staff(staff.staffId(), staff.isAdmin()), staff.isTemporary()));
  }

  /** ログインが切れるまでの時間。操作と数えず、期限を延ばさない（BR3.8）。切れていれば空。 */
  public Optional<Duration> remainingTime(Secret sessionToken) {
    return store
        .findSession(SessionTokens.hash(sessionToken))
        .filter(session -> session.staff().isActive())
        .map(session -> Duration.between(clock.instant(), session.endsAt()))
        .filter(Duration::isPositive);
  }

  /** 今の機器のログインだけを終える。すでに切れていても、失敗にしない（F6）。 */
  public void logOut(Secret sessionToken) {
    endSession(SessionTokens.hash(sessionToken), LoginEvents.End.LOGGED_OUT);
  }

  private void endSession(String hash, LoginEvents.End reason) {
    store.deleteSession(hash).ifPresent(staffId -> events.ended(staffId, reason, 1));
  }

  /**
   * 新しいパスワードを決める（F4、K9）。
   *
   * @return 今の機器の、新しいログインの値。ほかのログインはすべて終わる
   */
  public Result<Secret> changePassword(Actor actor, Secret newPassword) {
    var length = FieldErrors.lengthOf(newPassword.reveal());
    if (length < MIN_PASSWORD || length > MAX_PASSWORD) {
      return Result.refused(INVALID_LENGTH);
    }
    return passwordChecks.run(
        () -> transactions.runInOneTransaction(actor, () -> decidePassword(actor, newPassword)));
  }

  private Result<Secret> decidePassword(Actor actor, Secret newPassword) {
    var found = store.lockStaff(actor.id());
    if (found.isEmpty()) {
      return Result.refused(Refusal.NOT_FOUND);
    }
    var staff = found.get();
    if (staff.isTemporary() && passwords.matches(newPassword, staff.passwordProof())) {
      var errors = new FieldErrors();
      errors.add("newPassword", "仮のパスワードとは違うものにしてください。");
      return errors.toResult();
    }
    store.replacePassword(actor.id(), passwords.prove(newPassword), null);
    events.ended(actor.id(), LoginEvents.End.PASSWORD_DECIDED, store.deleteSessionsOf(actor.id()));
    record(actor, "password.decided", actor.id(), "パスワードを決めた");
    return Result.done(startSession(actor.id(), clock.instant()));
  }

  // ---- 許しと氏名 ----

  /** 管理者であることを確かめる（K2）。 */
  public Result<Actor> requireAdmin(Actor actor) {
    return actor.isStaff() && actor.isAdmin() ? Result.done(actor) : Result.refused(ADMIN_ONLY);
  }

  /** 画面に示す氏名（K2）。登録のない ID は含めない。 */
  public List<DisplayName> getDisplayNames(Collection<String> staffIds) {
    return staffIds.isEmpty() ? List.of() : store.findNames(staffIds);
  }

  // ---- 管理者の命令 ----

  /** 最初の管理者を作る（F1、BR3.11）。 */
  public Result<TemporaryPassword> createFirstAdmin(Actor actor, String staffId, String name) {
    var errors = new FieldErrors();
    if (!STAFF_ID.matcher(staffId).matches()) {
      errors.add("staffId", "半角の英字、数字、ハイフンで、20文字までで入れてください。");
    }
    errors.requireText("name", name, 50, "氏名を入れてください。");
    if (!errors.isEmpty()) {
      return errors.toResult();
    }
    return transactions.runInOneTransaction(
        actor,
        () -> {
          store.lockFirstAdmin();
          if (store.existsAdmin()) {
            return Result.refused(ADMIN_EXISTS);
          }
          var issued = issueTemporary(staffId);
          var proof = passwords.prove(issued.password());
          if (!store.insertAdmin(staffId, name, proof, issued.expiresAt())) {
            var taken = new FieldErrors();
            taken.add("staffId", "この担当者IDは使われています。");
            return taken.toResult();
          }
          record(actor, "admin.created", staffId, "最初の管理者を作った");
          return Result.done(issued);
        });
  }

  /** 管理者の仮のパスワードを出し直す（F2、BR3.12）。 */
  public Result<TemporaryPassword> reissueAdminPassword(Actor actor, String staffId) {
    if (!STAFF_ID.matcher(staffId).matches()) {
      return Result.refused(Refusal.NOT_FOUND);
    }
    return transactions.runInOneTransaction(
        actor,
        () -> {
          var staff = store.lockStaff(staffId);
          if (staff.filter(found -> found.isAdmin() && found.isActive()).isEmpty()) {
            return Result.refused(Refusal.NOT_FOUND);
          }
          var issued = issueTemporary(staffId);
          store.replacePassword(staffId, passwords.prove(issued.password()), issued.expiresAt());
          events.ended(staffId, LoginEvents.End.REISSUED, store.deleteSessionsOf(staffId));
          record(actor, "temporary-password.issued", staffId, "仮のパスワードを出し直した");
          return Result.done(issued);
        });
  }

  /** 操作の記録に残す。パスワードと氏名は渡さない（BR7.3）。 */
  private void record(Actor actor, String operationKind, String staffId, String content) {
    operationLog.appendEntry(actor, NewEntry.of(operationKind, "staff", staffId, content));
  }

  private TemporaryPassword issueTemporary(String staffId) {
    return new TemporaryPassword(
        staffId, passwords.createTemporary(), clock.instant().plus(TEMPORARY_TIME));
  }
}
