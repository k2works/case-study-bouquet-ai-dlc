package com.bouquet.accounts.internal;

import com.bouquet.shared.FieldReason;
import com.bouquet.shared.InputCheck;
import com.bouquet.shared.Limits;
import java.util.Optional;

/** 新しく決めるパスワードの決まりです（BR2.3、NFR4.2）。空白も含めて、入れたとおりに数えます。 */
final class PasswordRule {

  private PasswordRule() {}

  /** 決まりに合わないとき、password の欄の誤りとして足します。長すぎるときは、数えた長さも添えます。 */
  static void check(InputCheck check, String password) {
    violationOf(password)
        .ifPresent(reason ->
            check.reject(
                "password",
                reason,
                reason == FieldReason.TOO_LONG
                    ? String.valueOf(InputCheck.lengthOf(password))
                    : null));
  }

  /** 決まりに合わない理由を返します。合えば空です。 */
  static Optional<FieldReason> violationOf(String password) {
    if (password == null || password.isEmpty()) {
      return Optional.of(FieldReason.EMPTY);
    }
    int length = InputCheck.lengthOf(password);
    if (length < Limits.PASSWORD_MIN_LENGTH) {
      return Optional.of(FieldReason.TOO_SHORT);
    }
    if (length > Limits.PASSWORD_MAX_LENGTH) {
      return Optional.of(FieldReason.TOO_LONG);
    }
    return Optional.empty();
  }
}
