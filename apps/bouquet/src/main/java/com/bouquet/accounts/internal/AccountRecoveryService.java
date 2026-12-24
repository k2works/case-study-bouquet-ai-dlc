package com.bouquet.accounts.internal;

import com.bouquet.accounts.parts.AccountRecovery;
import com.bouquet.shared.FieldError;
import com.bouquet.shared.FieldReason;
import com.bouquet.shared.InputCheck;
import com.bouquet.shared.OperatorKind;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * パスワードの再設定と、得意先の本人の照合です（BR32.1、BR32.2）。
 *
 * <p>再設定は、1 つの取引で、アカウントの行をロックし、保存用の値を置き換え、ログインの失敗の記録とログインの状態を消します（NFR8.59）。
 */
@Service
class AccountRecoveryService implements AccountRecovery {

  private final AccountEdits edits;
  private final LoginFailures failures;
  private final LoginSessionStore sessions;
  private final PasswordHasher passwordHasher;
  private final TransactionTemplate transaction;

  AccountRecoveryService(
      AccountEdits edits,
      LoginFailures failures,
      LoginSessionStore sessions,
      PasswordHasher passwordHasher,
      TransactionTemplate transaction) {
    this.edits = edits;
    this.failures = failures;
    this.sessions = sessions;
    this.passwordHasher = passwordHasher;
    this.transaction = transaction;
  }

  @Override
  public Result<Long> resetPassword(OperatorKind kind, String email, char[] newPassword) {
    try {
      String password = new String(newPassword);
      return PasswordRule.violationOf(password)
          .<Result<Long>>map(reason ->
              Result.invalid(
                  List.of(
                      new FieldError(
                          "password",
                          null,
                          reason,
                          reason == FieldReason.TOO_LONG
                              ? String.valueOf(InputCheck.lengthOf(password))
                              : null))))
          .orElseGet(() -> replaced(kind, EmailAddress.normalize(email), password));
    } finally {
      // 保存用の値を作ったら、すぐ捨てる
      Arrays.fill(newPassword, '\0');
    }
  }

  @Override
  public Result<Boolean> verifyCustomer(String email, String name, String phone) {
    InputCheck check = new InputCheck();
    String typedName = normalizedName(name);
    String typedPhone = digitsOf(phone);
    if (typedName.isEmpty()) {
      check.reject("name", FieldReason.EMPTY);
    }
    if (typedPhone.isEmpty()) {
      check.reject("phone", FieldReason.EMPTY);
    }
    return check.resultOf(() -> matches(EmailAddress.normalize(email), typedName, typedPhone));
  }

  private Result<Long> replaced(OperatorKind kind, String email, String password) {
    String hash = passwordHasher.hash(password);
    return transaction.execute(status -> {
      Optional<Long> accountId = edits.lockByEmail(kind, email);
      if (accountId.isEmpty()) {
        status.setRollbackOnly();
        return Result.refused(RefusalReason.NOT_FOUND);
      }
      edits.replacePasswordHash(kind, accountId.get(), hash);
      // 互いを待って止まらないように、いつも、失敗の記録、ログインの状態の順に触る
      failures.forget(kind, email);
      sessions.removeAllOf(kind, accountId.get());
      return Result.ok(accountId.get());
    });
  }

  /** 登録がない、消した会員、氏名か電話番号が違う、のどれも、同じ false にします。 */
  private boolean matches(String email, String typedName, String typedPhone) {
    if (EmailAddress.isErased(email)) {
      return false;
    }
    return edits
        .customerByEmail(email)
        .filter(customer -> normalizedName(customer.name()).equals(typedName))
        .filter(customer -> digitsOf(customer.phone()).equals(typedPhone))
        .isPresent();
  }

  /** 前後の空白を除き、全角と半角の違い（互換正規化）をそろえます。 */
  private static String normalizedName(String name) {
    return InputCheck.strip(Normalizer.normalize(InputCheck.strip(name), Normalizer.Form.NFKC));
  }

  /** 互換正規化の後、数字だけを残します（ハイフンと空白を除く）。 */
  private static String digitsOf(String phone) {
    return Normalizer.normalize(InputCheck.strip(phone), Normalizer.Form.NFKC)
        .replaceAll("[^0-9]", "");
  }
}
