package com.bouquet.accounts.internal;

import com.bouquet.accounts.internal.LoginAccounts.Account;
import com.bouquet.accounts.screen.Credentials;
import com.bouquet.accounts.screen.LoginTicket;
import com.bouquet.shared.EntranceSteps;
import com.bouquet.shared.EventLog;
import com.bouquet.shared.FieldReason;
import com.bouquet.shared.InputCheck;
import com.bouquet.shared.JapanClock;
import com.bouquet.shared.Limits;
import com.bouquet.shared.OperatorKind;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.SessionToken;
import java.util.Optional;
import java.util.OptionalInt;
import org.springframework.stereotype.Component;

/**
 * ログインを、段に分けて行います（BR9.1〜BR9.6、security-design.md の段の表）。
 *
 * <p>先に 1 回失敗したと数えてから、接続を返してパスワードを計算し、合えば記録を消します。計算の途中で止まっても、安全な側（失敗）に倒れます。
 */
@Component
class LoginSteps {

  private final LoginAccounts accounts;
  private final LoginFailures failures;
  private final PasswordHasher passwordHasher;
  private final HashingSlots slots;
  private final StepLimits limits;
  private final LoginOpener opener;
  private final OldRecordCleaner cleaner;
  private final JapanClock clock;

  LoginSteps(
      LoginAccounts accounts,
      LoginFailures failures,
      PasswordHasher passwordHasher,
      HashingSlots slots,
      StepLimits limits,
      LoginOpener opener,
      OldRecordCleaner cleaner,
      JapanClock clock) {
    this.accounts = accounts;
    this.failures = failures;
    this.passwordHasher = passwordHasher;
    this.slots = slots;
    this.limits = limits;
    this.opener = opener;
    this.cleaner = cleaner;
    this.clock = clock;
  }

  Result<LoginTicket> login(
      EntranceSteps steps, OperatorKind kind, SessionToken current, Credentials credentials) {
    StepLimits.Watch watch = limits.start();
    return checkedInput(credentials)
        .then(entered -> attempt(steps, kind, entered))
        .then(attempt -> {
          Result<LoginTicket> result =
              attempt.succeeded()
                  ? open(steps, watch, current, attempt, credentials.email())
                  : refusalOf(kind, attempt);
          cleaner.clean(steps, watch);
          return result;
        });
  }

  /** 空の欄は欄ごとに、長すぎる値は合わないものとして断ります。どちらも、数えず、計算もしません（BR9.2、BR9.5）。 */
  private static Result<Credentials> checkedInput(Credentials credentials) {
    InputCheck check = new InputCheck();
    String email = InputCheck.strip(credentials.email());
    if (email.isEmpty()) {
      check.reject("email", FieldReason.EMPTY);
    }
    String password = credentials.password();
    if (password == null || password.isEmpty()) {
      check.reject("password", FieldReason.EMPTY);
    }
    return check
        .resultOf(() -> credentials)
        .then(entered ->
            InputCheck.lengthOf(email) > Limits.EMAIL_LENGTH
                    || InputCheck.lengthOf(password) > Limits.PASSWORD_MAX_LENGTH
                ? Result.refused(RefusalReason.CREDENTIALS_MISMATCH)
                : Result.ok(entered));
  }

  /** 数えてから照合します。停止中なら、計算せずに断ります。混んでいて番が来ない人を数えないように、番は数える前に取ります。 */
  private Result<Attempt> attempt(EntranceSteps steps, OperatorKind kind, Credentials credentials) {
    return slots.inSlot(() ->
        steps
            .save(() -> countFirst(kind, credentials.email()))
            .map(counted -> matched(counted, credentials.password())));
  }

  private Result<Counted> countFirst(OperatorKind kind, String email) {
    limits.limitThisSave();
    OptionalInt count = failures.count(kind, email, clock.now());
    return count.isEmpty()
        ? Result.refused(RefusalReason.LOGIN_STOPPED)
        : Result.ok(new Counted(count.getAsInt(), accounts.find(kind, email)));
  }

  /** アカウントがなくても、同じ強さの計算を 1 回行います（NFR4.9）。 */
  private Attempt matched(Counted counted, String password) {
    boolean matches =
        counted
            .account()
            .map(account -> passwordHasher.matches(password, account.passwordHash()))
            .orElseGet(() -> passwordHasher.matchesNobody(password));
    return new Attempt(counted.count(), counted.account(), matches);
  }

  /** 確かめた後に、停止、消去、再設定が先に保存されていたら、ログインの状態を作りません（NFR4.16）。 */
  private Result<LoginTicket> open(
      EntranceSteps steps,
      StepLimits.Watch watch,
      SessionToken current,
      Attempt attempt,
      String email) {
    watch.requireTimeToSave();
    return steps.save(() -> {
      limits.limitThisSave();
      Account account = attempt.account().orElseThrow();
      return opener.openIfUnchanged(current, account.operator(), email, account.passwordHash());
    });
  }

  private static Result<LoginTicket> refusalOf(OperatorKind kind, Attempt attempt) {
    if (attempt.inactive()) {
      EventLog.staffInactive();
    }
    if (attempt.count() < LoginRules.FAILURES_TO_LOCK) {
      return Result.refused(RefusalReason.CREDENTIALS_MISMATCH);
    }
    EventLog.loginLocked(kind);
    return Result.refused(RefusalReason.LOGIN_STOPPED);
  }

  /** 数えた結果と、見つかったアカウントです。 */
  private record Counted(int count, Optional<Account> account) {}

  /** 照合した結果です。 */
  private record Attempt(int count, Optional<Account> account, boolean matches) {

    boolean succeeded() {
      return matches && !inactive();
    }

    boolean inactive() {
      return account.isPresent() && !account.get().active();
    }
  }
}
