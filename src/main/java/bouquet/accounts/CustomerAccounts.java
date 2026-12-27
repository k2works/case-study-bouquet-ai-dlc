package bouquet.accounts;

import bouquet.accounts.calculation.CustomerRules;
import bouquet.accounts.calculation.LoginAttemptRules;
import bouquet.operationlog.NewEntry;
import bouquet.operationlog.OperationLog;
import bouquet.shared.Actor;
import bouquet.shared.Conflict;
import bouquet.shared.FieldErrors;
import bouquet.shared.Refusal;
import bouquet.shared.Result;
import bouquet.shared.Secret;
import bouquet.shared.ServiceFlag;
import bouquet.shared.database.Transactions;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 得意先とログイン（K2 の identifyCustomer、requireActiveCustomer ほか、K9 の得意先の分）。
 *
 * <p>パスワードの確かめは、保存場所へのつなぎも共通の門の席も持たずに行う（NFR5.1、NFR3.21）。ログインの失敗は、確かめの前に数える。
 * 個人情報（氏名、メールアドレス）は、記録にも出来事にも出さない。
 */
@Service
public class CustomerAccounts {
  private static final Logger LOG = LoggerFactory.getLogger(CustomerAccounts.class);

  /** ログインの 3 つの失敗（登録なし、パスワード違い、使えない得意先）は、同じ理由で断る。 */
  public static final String LOGIN_FAILED = Accounts.LOGIN_FAILED;

  public static final String LOGIN_LOCKED = Accounts.LOGIN_LOCKED;
  public static final String TEMPORARY_EXPIRED = Accounts.TEMPORARY_EXPIRED;
  public static final String NOT_LOGGED_IN = Refusal.NOT_LOGGED_IN;
  public static final String SESSION_EXPIRED = Accounts.SESSION_EXPIRED;
  public static final String ACCOUNT_STOPPED = Accounts.ACCOUNT_STOPPED;
  public static final String INVALID_LENGTH = Accounts.INVALID_LENGTH;

  /** 登録のとき、使える得意先に同じメールアドレスがある。 */
  public static final String EMAIL_TAKEN = "email-taken";

  /** 休止の間の、社内と得意先の確かめの断り。 */
  public static final String SERVICE_SUSPENDED = Accounts.SERVICE_SUSPENDED;

  /** 個人情報をすでに消した得意先。 */
  public static final String ALREADY_ERASED = "already-erased";

  /** 確定の途中の注文の終わりを、待ちきれなかった。 */
  public static final String SUSPEND_TIMEOUT = "suspend-timeout";

  /** 得意先を使えなくする取引の回数と、1 回ごとに行の押さえを待つ時間（合わせて 10 秒）。 */
  private static final int SUSPEND_ATTEMPTS = 2;

  private static final Duration SUSPEND_LOCK_WAIT = Duration.ofSeconds(5);

  /** 仮のパスワードの有効な時間（24 時間）。 */
  static final Duration TEMPORARY_TIME = Duration.ofHours(24);

  /** 氏名で探す問い合わせの上限の時間と件数。 */
  private static final Duration SEARCH_LIMIT = Duration.ofMillis(1500);

  private static final int SEARCH_MAX = 200;

  private static final Pattern CUSTOMER_ID = Pattern.compile("[0-9a-f]{32}");
  private static final SecureRandom RANDOM = new SecureRandom();

  private final CustomerStore store;
  private final LoginAttempts attempts;
  private final Passwords passwords;
  private final OperationLog operationLog;
  private final Transactions transactions;
  private final Clock clock;
  private final ServiceFlag serviceFlag;

  CustomerAccounts(
      CustomerStore store,
      LoginAttempts attempts,
      Passwords passwords,
      OperationLog operationLog,
      Transactions transactions,
      Clock clock,
      ServiceFlag serviceFlag) {
    this.serviceFlag = serviceFlag;
    this.store = store;
    this.attempts = attempts;
    this.passwords = passwords;
    this.operationLog = operationLog;
    this.transactions = transactions;
    this.clock = clock;
  }

  // ---- 登録とログイン ----

  /**
   * 得意先として登録し、そのままログインした状態にする（BR29.1）。
   *
   * @return 機器に渡すログインの値
   */
  public Result<LoginGrant> register(String name, String email, Secret password) {
    var normalized = CustomerRules.normalizeEmail(email);
    var errors = new FieldErrors();
    if (!CustomerRules.isValidName(name)) {
      errors.add("name", "氏名は 1 文字以上 50 文字以内で入れてください。");
    }
    if (!CustomerRules.isValidEmail(normalized)) {
      errors.add("email", "メールアドレスの形で入れてください。");
    }
    if (!CustomerRules.isValidPasswordLength(password.reveal())) {
      errors.add("password", "パスワードは 12 文字以上 64 文字以内で入れてください。");
    }
    if (!errors.isEmpty()) {
      return errors.toResult();
    }
    var proof = passwords.runForCustomer(() -> passwords.prove(password));
    var customerId = newCustomerId();
    return transactions.runInOneTransaction(
        Actor.system("customer-register"),
        () -> {
          var now = clock.instant();
          if (!store.insert(customerId, name, normalized, proof, now)) {
            return Result.refused(EMAIL_TAKEN);
          }
          var token = startSession(customerId, now);
          LOG.atInfo()
              .addKeyValue("event", "customer.registered")
              .addKeyValue("customerId", customerId)
              .log("得意先が登録しました。");
          return Result.done(new LoginGrant(token, false));
        });
  }

  /** ログインする（BR29.2、BR29.4）。失敗は、確かめの前に数える。 */
  public Result<LoginGrant> logIn(String email, Secret password) {
    var normalized = CustomerRules.normalizeEmail(email);
    var digest = LoginAttempts.digestOf(normalized);
    var now = clock.instant();
    var state = attempts.count(digest, now);
    if (state.attempts() > LoginAttemptRules.MAX_FAILURES
        && LoginAttemptRules.isLocked(state, now)) {
      return Result.refused(LOGIN_LOCKED);
    }
    var found =
        CustomerRules.isValidEmail(normalized)
            ? store.findByEmail(normalized)
            : Optional.<Customer>empty();
    var isMatch =
        passwords.runForCustomer(() -> {
          if (found.isEmpty() || found.get().passwordProof() == null) {
            passwords.matchNobody(password);
            return false;
          }
          return passwords.matches(password, found.get().passwordProof());
        });
    if (!isMatch) {
      var kind = found.isEmpty() ? "unregistered" : "wrong-password";
      var id = found.map(Customer::customerId).orElse(null);
      var isLockedNow = LoginAttemptRules.isLocked(state, now);
      logFailure(kind, id, isLockedNow);
      return isLockedNow ? Result.refused(LOGIN_LOCKED) : Result.refused(LOGIN_FAILED);
    }
    var customer = found.orElseThrow();
    if (!customer.isUsable()) {
      logFailure("unusable", customer.customerId(), false);
      return Result.refused(LOGIN_FAILED);
    }
    if (customer.hasExpiredTemporaryPassword(now)) {
      return Result.refused(TEMPORARY_EXPIRED);
    }
    var upgraded =
        passwords.needsUpgrade(customer.passwordProof())
            ? passwords.runForCustomer(() -> passwords.prove(password))
            : null;
    return transactions.runInOneTransaction(
        Actor.system("customer-log-in"),
        () -> {
          var latest = store.find(customer.customerId());
          if (latest.isEmpty() || !latest.get().isUsable()) {
            return Result.refused(LOGIN_FAILED);
          }
          if (upgraded != null) {
            store.upgradeProof(customer.customerId(), upgraded);
          }
          store.deleteIdleSessionsOf(customer.customerId(), now.minus(CustomerSession.IDLE_LIMIT));
          attempts.reset(digest);
          var token = startSession(customer.customerId(), now);
          LOG.atInfo()
              .addKeyValue("event", "customer-login.succeeded")
              .addKeyValue("customerId", customer.customerId())
              .log("得意先がログインしました。");
          return Result.done(new LoginGrant(token, customer.isTemporary()));
        });
  }

  /** ログインの失敗を、日ごとに数えられるよう残す。氏名、メールアドレス、パスワードは入れない。 */
  private static void logFailure(String kind, @Nullable String customerId, boolean isLocked) {
    LOG.atInfo()
        .addKeyValue("event", "customer.login-failed")
        .addKeyValue("kind", kind)
        .addKeyValue("customerId", customerId)
        .log("得意先のログインに失敗しました。");
    if (isLocked) {
      LOG.atWarn()
          .addKeyValue("event", "customer.account-locked")
          .addKeyValue("kind", kind)
          .addKeyValue("customerId", customerId)
          .log("得意先のログインを締め出しました。");
    }
  }

  private Secret startSession(String customerId, Instant now) {
    var token = SessionTokens.create();
    store.insertSession(SessionTokens.hash(token), customerId, now);
    return token;
  }

  /** 操作する得意先を確かめ、ログインの期限を延ばす（BR29.6）。受け付ける側が、すべての操作で最初に呼ぶ。 */
  public Result<CustomerIdentity> identifyCustomer(Secret sessionToken) {
    if (serviceFlag.isSuspended()) {
      return Result.refused(SERVICE_SUSPENDED);
    }
    var hash = SessionTokens.hash(sessionToken);
    return transactions.runKeepingChanges(
        Actor.system("identify-customer"), () -> checkSession(hash));
  }

  private Result<CustomerIdentity> checkSession(String hash) {
    var found = store.findSession(hash);
    if (found.isEmpty()) {
      return Result.refused(NOT_LOGGED_IN);
    }
    var session = found.get();
    var customer = session.customer();
    var now = clock.instant();
    if (session.isIdleExpired(now)) {
      store.deleteSession(hash);
      return Result.refused(SESSION_EXPIRED, SessionExpiry.IDLE);
    }
    if (!customer.isUsable()) {
      store.deleteSession(hash);
      return Result.refused(ACCOUNT_STOPPED);
    }
    if (customer.hasExpiredTemporaryPassword(now)) {
      store.deleteSession(hash);
      return Result.refused(SESSION_EXPIRED, SessionExpiry.TEMPORARY_PASSWORD);
    }
    if (!store.touchSession(hash, now)) {
      return Result.refused(NOT_LOGGED_IN);
    }
    return Result.done(
        new CustomerIdentity(Actor.customer(customer.customerId()), customer.isTemporary()));
  }

  /** ログインが切れるまでの時間。操作と数えず、期限を延ばさない。切れていれば空。 */
  public Optional<Duration> remainingTime(Secret sessionToken) {
    return store
        .findSession(SessionTokens.hash(sessionToken))
        .filter(session -> session.customer().isUsable())
        .map(session ->
            Duration.between(
                clock.instant(), session.lastUsedAt().plus(CustomerSession.IDLE_LIMIT)))
        .filter(Duration::isPositive);
  }

  /** 今の機器のログインだけを終える。すでに切れていても、失敗にしない。 */
  public void logOut(Secret sessionToken) {
    store.deleteSession(SessionTokens.hash(sessionToken));
  }

  // ---- 許しと氏名 ----

  /**
   * 得意先が使えることを確かめ、その行を、まとまりが終わるまで更新の押さえで押さえる（K2。注文の確定が、まとまりの中で最初に呼ぶ）。
   *
   * <p>押さえている間、停止と個人情報の消去は待つ。
   */
  public Result<Actor> requireActiveCustomer(Actor actor) {
    if (!TransactionSynchronizationManager.isActualTransactionActive()) {
      throw new IllegalStateException("得意先を押さえるには、まとまりの中で呼んでください。");
    }
    if (actor.kind() != Actor.Kind.CUSTOMER) {
      return Result.refused(NOT_LOGGED_IN);
    }
    return store
        .lock(actor.id())
        .filter(Customer::isUsable)
        .map(found -> Result.done(actor))
        .orElseGet(() -> Result.refused(ACCOUNT_STOPPED));
  }

  /** 仮のパスワードで入ったばかりで、新しいパスワードを決める必要があるか。 */
  public boolean mustChangePassword(Actor actor) {
    return actor.kind() == Actor.Kind.CUSTOMER
        && store.find(actor.id()).map(Customer::isTemporary).orElse(false);
  }

  /** 画面に示す氏名（K2）。個人情報を消した得意先は、消したことだけを示す。登録のない番号は含めない。 */
  public List<CustomerName> getCustomerNames(Collection<String> customerIds) {
    return customerIds.isEmpty() ? List.of() : store.findNames(customerIds);
  }

  /** 氏名の一部で、得意先の番号を探す（K2）。文字は、LIKE の記号も含めて、そのままの文字として探す。 */
  public List<String> findCustomersByName(String namePart) {
    var part = namePart.strip();
    if (part.isEmpty()) {
      return List.of();
    }
    var escaped = part.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    return transactions.readWithin(SEARCH_LIMIT, () -> store.findIdsByName(escaped, SEARCH_MAX));
  }

  /** 社内の画面（S9）に示す得意先。パスワードの情報は含めない。 */
  public Result<List<CustomerRecord>> getCustomers(Actor actor, Collection<String> customerIds) {
    if (!actor.isStaff()) {
      return Result.refused(NOT_LOGGED_IN);
    }
    if (customerIds.isEmpty()) {
      return Result.done(List.of());
    }
    return Result.done(
        store.findAll(customerIds).stream()
            .map(customer ->
                new CustomerRecord(
                    customer.customerId(),
                    customer.name(),
                    customer.email(),
                    customer.isActive(),
                    customer.anonymizedAt() != null,
                    customer.version()))
            .toList());
  }

  // ---- パスワード ----

  /**
   * 新しいパスワードを決める（K9）。前のパスワードをすぐ使えなくし、版を進め、ほかのログインをすべて終える。
   *
   * @return 今の機器の、新しいログインの値
   */
  public Result<Secret> changePassword(Actor actor, Secret newPassword) {
    if (actor.kind() != Actor.Kind.CUSTOMER) {
      return Result.refused(NOT_LOGGED_IN);
    }
    if (!CustomerRules.isValidPasswordLength(newPassword.reveal())) {
      return Result.refused(INVALID_LENGTH);
    }
    var before = store.find(actor.id());
    if (before.isEmpty() || !before.get().isUsable()) {
      return Result.refused(ACCOUNT_STOPPED);
    }
    var proof = before.get().passwordProof();
    var isSame =
        before.get().isTemporary()
            && proof != null
            && passwords.runForCustomer(() -> passwords.matches(newPassword, proof));
    if (isSame) {
      var errors = new FieldErrors();
      errors.add("newPassword", "仮のパスワードとは違うものにしてください。");
      return errors.toResult();
    }
    var newProof = passwords.runForCustomer(() -> passwords.prove(newPassword));
    return transactions.runInOneTransaction(
        actor,
        () -> {
          var locked = store.lock(actor.id());
          if (locked.isEmpty() || !locked.get().isUsable()) {
            return Result.refused(ACCOUNT_STOPPED);
          }
          if (locked.get().version() != before.get().version()) {
            return Result.refused(Refusal.CHANGED_BY_OTHER);
          }
          store.replacePassword(actor.id(), newProof, null);
          store.deleteSessionsOf(actor.id());
          return Result.done(startSession(actor.id(), clock.instant()));
        });
  }

  /**
   * 使用中の得意先に、仮のパスワードを出す（K9。社内の担当者のだれでも出せる）。
   *
   * @param readVersion S9 が開いたときに読んだ版。今と違えば、何も変えずに断る
   */
  public Result<TemporaryPassword> issueTemporaryPassword(
      Actor actor, String customerId, int readVersion) {
    if (!actor.isStaff()) {
      return Result.refused(NOT_LOGGED_IN);
    }
    if (!CUSTOMER_ID.matcher(customerId).matches()) {
      return Result.refused(Refusal.NOT_FOUND);
    }
    var password = passwords.createTemporary();
    var proof = passwords.runForStaff(() -> passwords.prove(password));
    var expiresAt = clock.instant().plus(TEMPORARY_TIME);
    return transactions.runInOneTransaction(
        actor,
        () -> {
          var locked = store.lock(customerId);
          if (locked.isEmpty()) {
            return Result.refused(Refusal.NOT_FOUND);
          }
          var customer = locked.get();
          if (customer.version() != readVersion) {
            return Result.refused(
                Refusal.CHANGED_BY_OTHER, new Conflict(null, null, recordOf(customer)));
          }
          if (!customer.isUsable()) {
            return Result.refused(ACCOUNT_STOPPED);
          }
          store.replacePassword(customerId, proof, expiresAt);
          store.deleteSessionsOf(customerId);
          if (customer.email() != null) {
            attempts.reset(LoginAttempts.digestOf(customer.email()));
          }
          operationLog.appendEntry(
              actor,
              new NewEntry(
                  "customer.temporary-password-issued",
                  "customer",
                  customerId,
                  null,
                  customerId,
                  "仮のパスワードを出した",
                  null));
          return Result.done(new TemporaryPassword(customerId, password, expiresAt));
        });
  }

  private static CustomerRecord recordOf(Customer customer) {
    return new CustomerRecord(
        customer.customerId(),
        customer.name(),
        customer.email(),
        customer.isActive(),
        customer.anonymizedAt() != null,
        customer.version());
  }

  // ---- 個人情報を消す求めのための停止と消去（U8。呼び元は privacy だけ） ----

  /**
   * 得意先を使えない状態にし、ログインの状態を終える。確定の途中の注文があれば、終わりを待つ（BR46.3）。
   *
   * <p>取引を 2 回まで行い、1 回ごとに行の押さえを 5 秒まで待つ。待ちきれなければ suspend-timeout で断り、得意先は使える状態のまま。
   * すでに使えない状態なら、何も変えず成功する。
   *
   * @return 終えたログインの状態の件数
   */
  public Result<Integer> suspendCustomer(String customerId) {
    if (!CUSTOMER_ID.matcher(customerId).matches()) {
      return Result.refused(Refusal.NOT_FOUND);
    }
    for (var attempt = 1; attempt <= SUSPEND_ATTEMPTS; attempt++) {
      try {
        return transactions.runInOneTransaction(
            Actor.system("customer-suspend"),
            () -> {
              store.limitLockWait(SUSPEND_LOCK_WAIT);
              var locked = store.lock(customerId);
              if (locked.isEmpty()) {
                return Result.refused(Refusal.NOT_FOUND);
              }
              if (locked.get().anonymizedAt() != null) {
                return Result.refused(ALREADY_ERASED);
              }
              if (locked.get().isActive()) {
                store.deactivate(customerId);
              }
              return Result.done(store.deleteSessionsOf(customerId));
            });
      } catch (DataAccessException e) {
        if (!isLockTimeout(e)) {
          throw e;
        }
        LOG.atInfo()
            .addKeyValue("event", "privacy.suspend-waiting")
            .addKeyValue("customerId", customerId)
            .addKeyValue("attempt", attempt)
            .log("確定の途中の注文の終わりを待ちきれませんでした。");
      }
    }
    return Result.refused(SUSPEND_TIMEOUT);
  }

  /** 得意先を読む（U8 の手順が使う。読み取りだけ）。なければ空。 */
  public Optional<CustomerRecord> findCustomer(String customerId) {
    if (!CUSTOMER_ID.matcher(customerId).matches()) {
      return Optional.empty();
    }
    return store.find(customerId).map(CustomerAccounts::recordOf);
  }

  /** 行の押さえを待つ時間の切れ（SQLSTATE 55P03）か。 */
  private static boolean isLockTimeout(Throwable failure) {
    for (var cause = failure; cause != null; cause = cause.getCause()) {
      if (cause instanceof java.sql.SQLException sql && "55P03".equals(sql.getSQLState())) {
        return true;
      }
    }
    return false;
  }

  /** 得意先を使える状態に戻し、版を 1 進める。すでに使えるなら、何も変えない（BR46.6）。 */
  public Result<CustomerRecord> resumeCustomer(String customerId) {
    if (!CUSTOMER_ID.matcher(customerId).matches()) {
      return Result.refused(Refusal.NOT_FOUND);
    }
    return transactions.runInOneTransaction(
        Actor.system("customer-resume"),
        () -> {
          var locked = store.lock(customerId);
          if (locked.isEmpty()) {
            return Result.refused(Refusal.NOT_FOUND);
          }
          if (locked.get().anonymizedAt() != null) {
            return Result.refused(ALREADY_ERASED);
          }
          if (!locked.get().isActive()) {
            store.activate(customerId);
          }
          return Result.done(recordOf(store.find(customerId).orElseThrow()));
        });
  }

  /**
   * 氏名、メールアドレス、パスワードの情報を消し、ログインの状態を終え、使えない状態にする（BR46.3）。何度行っても同じ。
   *
   * <p>得意先の行を先に押さえる（押さえる順の先頭）。呼ぶ側の取引に加わる。
   */
  public Result<CustomerRecord> anonymizeCustomer(String customerId) {
    if (!CUSTOMER_ID.matcher(customerId).matches()) {
      return Result.refused(Refusal.NOT_FOUND);
    }
    return transactions.runInOneTransaction(
        Actor.system("customer-anonymize"),
        () -> {
          var locked = store.lock(customerId);
          if (locked.isEmpty()) {
            return Result.refused(Refusal.NOT_FOUND);
          }
          var customer = locked.get();
          if (customer.anonymizedAt() == null) {
            if (customer.email() != null) {
              attempts.reset(LoginAttempts.digestOf(customer.email()));
            }
            store.anonymize(customerId, clock.instant());
          }
          store.deleteSessionsOf(customerId);
          return Result.done(recordOf(store.find(customerId).orElseThrow()));
        });
  }

  // ---- 片付け ----

  /** 期限切れのログインの状態を、件数を区切って消す。消した件数を返す。 */
  public int purgeExpiredSessions(int limit) {
    return store.purgeSessions(clock.instant().minus(CustomerSession.IDLE_LIMIT), limit);
  }

  /** 期限切れのログインの試行を、件数を区切って消す。消した件数を返す。 */
  public int purgeExpiredAttempts(int limit) {
    return attempts.purgeExpired(clock.instant().minus(LoginAttemptRules.LOCK_TIME), limit);
  }

  private static String newCustomerId() {
    var bytes = new byte[16];
    RANDOM.nextBytes(bytes);
    return HexFormat.of().formatHex(bytes);
  }
}
