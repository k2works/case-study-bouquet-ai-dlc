package bouquet.accounts;

import bouquet.operationlog.NewEntry;
import bouquet.operationlog.OperationLog;
import bouquet.shared.Actor;
import bouquet.shared.FieldErrors;
import bouquet.shared.Refusal;
import bouquet.shared.Result;
import bouquet.shared.Secret;
import bouquet.shared.ServiceFlag;
import bouquet.shared.database.Transactions;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;

/** 担当者とログイン（K2、K9 の changePassword、最初の管理者）。 */
@Service
public class Accounts {
  public static final String LOGIN_FAILED = "login-failed";
  public static final String LOGIN_LOCKED = "login-locked";
  public static final String TEMPORARY_EXPIRED = "temporary-expired";
  public static final String NOT_LOGGED_IN = Refusal.NOT_LOGGED_IN;

  /** details は SessionExpiry。 */
  public static final String SESSION_EXPIRED = "session-expired";

  public static final String ACCOUNT_STOPPED = "account-stopped";
  public static final String SERVICE_SUSPENDED = "service-suspended";
  public static final String INVALID_LENGTH = "invalid-length";
  public static final String ADMIN_ONLY = Refusal.ADMIN_ONLY;
  public static final String ADMIN_EXISTS = "admin-exists";

  /** 操作がないまま使える時間。 */
  public static final Duration IDLE_LIMIT = StaffSession.IDLE_LIMIT;

  /** 仮のパスワードを使える時間（BR3.4）。 */
  static final Duration TEMPORARY_TIME = Duration.ofHours(24);

  private static final int MAX_FAILURES = 5;
  private static final Duration LOCK_TIME = Duration.ofMinutes(15);
  private static final int MIN_PASSWORD = 12;
  private static final int MAX_PASSWORD = 64;

  private final AccountStore store;
  private final Passwords passwords;
  private final LoginEvents events;
  private final OperationLog operationLog;
  private final Transactions transactions;
  private final Clock clock;
  private final ServiceStateStore serviceStates;
  private final ServiceFlag serviceFlag;

  Accounts(
      AccountStore store,
      Passwords passwords,
      LoginEvents events,
      OperationLog operationLog,
      Transactions transactions,
      Clock clock,
      ServiceStateStore serviceStates,
      ServiceFlag serviceFlag) {
    this.serviceStates = serviceStates;
    this.serviceFlag = serviceFlag;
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
    return passwords.runForStaff(() ->
        transactions.runKeepingChanges(
            Actor.system("log-in"), () -> checkLogin(staffId, password)));
  }

  private Result<LoginGrant> checkLogin(String staffId, Secret password) {
    var found =
        StaffRules.isStaffId(staffId) ? store.lockStaff(staffId) : Optional.<StaffMember>empty();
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
    if (serviceFlag.isSuspended()) {
      return Result.refused(SERVICE_SUSPENDED);
    }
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
    return passwords.runForStaff(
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
    store.replacePassword(
        actor.id(),
        passwords.prove(newPassword),
        null,
        StaffMembers.Update.by(actor, clock.instant()));
    events.ended(actor.id(), LoginEvents.End.PASSWORD_DECIDED, store.deleteSessionsOf(actor.id()));
    record(actor, "password.decided", actor.id(), "パスワードを決めた");
    return Result.done(startSession(actor.id(), clock.instant()));
  }

  // ---- 許しと氏名 ----

  /** 担当者であることを確かめる（K2）。役割は問わない。得意先のログインの状態は not-logged-in で断る。 */
  public Result<Actor> requireStaff(Actor actor) {
    return actor.isStaff() ? Result.done(actor) : Result.refused(Refusal.NOT_LOGGED_IN);
  }

  /** 管理者であることを確かめる（K2）。 */
  public Result<Actor> requireAdmin(Actor actor) {
    return actor.isStaff() && actor.isAdmin() ? Result.done(actor) : Result.refused(ADMIN_ONLY);
  }

  /** 画面に示す氏名（K2）。登録のない ID は含めない。 */
  public List<DisplayName> getDisplayNames(Collection<String> staffIds) {
    return staffIds.isEmpty() ? List.of() : store.findNames(staffIds);
  }

  /** 停止中の人も含む全員を、担当者 ID の順に返す（BR12.3）。 */
  public List<StaffChoice> getStaffChoices() {
    return store.findChoices();
  }

  // ---- 管理者の命令 ----

  /** 最初の管理者を作る（F1、BR3.11）。 */
  public Result<TemporaryPassword> createFirstAdmin(Actor actor, String staffId, String name) {
    var errors = new FieldErrors();
    StaffRules.checkStaffId(errors, staffId);
    StaffRules.checkName(errors, name);
    if (!errors.isEmpty()) {
      return errors.toResult();
    }
    return transactions.runInOneTransaction(
        actor,
        () -> {
          store.lockAdministration();
          if (store.existsAdmin()) {
            return Result.refused(ADMIN_EXISTS);
          }
          var issued = issueTemporary(staffId);
          var proof = passwords.prove(issued.password());
          var update = StaffMembers.Update.by(actor, clock.instant());
          if (!store.insertStaff(staffId, name, true, proof, issued.expiresAt(), update)) {
            return StaffRules.staffIdTaken();
          }
          record(actor, "admin.created", staffId, "最初の管理者を作った");
          return Result.done(issued);
        });
  }

  /** 管理者の仮のパスワードを出し直す（F2、BR3.12）。 */
  public Result<TemporaryPassword> reissueAdminPassword(Actor actor, String staffId) {
    if (!StaffRules.isStaffId(staffId)) {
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
          store.replacePassword(
              staffId,
              passwords.prove(issued.password()),
              issued.expiresAt(),
              StaffMembers.Update.by(actor, clock.instant()));
          events.ended(staffId, LoginEvents.End.REISSUED, store.deleteSessionsOf(staffId));
          record(actor, "temporary-password.issued", staffId, "仮のパスワードを出し直した");
          return Result.done(issued);
        });
  }

  // ---- 休止（U8。呼び元は privacy だけ） ----

  /** 保存場所の休止の状態。 */
  public ServiceState getServiceState() {
    return serviceStates.read();
  }

  /**
   * 休止を始める。すでに休止なら、何も変えない（BR48.1）。理由は restore-redo。旗と印は、呼ぶ側が扱う。
   *
   * @return 今の状態
   */
  public Result<ServiceState> suspendService() {
    return transactions.runInOneTransaction(
        Actor.system("service-suspend"),
        () -> {
          var current = serviceStates.lock();
          if (!current.isSuspended()) {
            serviceStates.write(true, "restore-redo", clock.instant());
          }
          return Result.done(serviceStates.read());
        });
  }

  /** 休止を終える。休止でなければ、何も変えない。旗と印は、呼ぶ側が扱う。 */
  public Result<ServiceState> resumeService() {
    return transactions.runInOneTransaction(
        Actor.system("service-resume"),
        () -> {
          var current = serviceStates.lock();
          if (current.isSuspended()) {
            serviceStates.write(false, "", clock.instant());
          }
          return Result.done(serviceStates.read());
        });
  }

  /**
   * 社内と得意先のログインの状態を、すべて終える（BR48.3）。何度行っても同じ。
   *
   * @return 終えた件数
   */
  public int endAllSessions() {
    return transactions
        .runInOneTransaction(
            Actor.system("end-all-sessions"),
            () ->
                Result.done(
                    serviceStates.deleteAllStaffSessions()
                        + serviceStates.deleteAllCustomerSessions()))
        .value();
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
