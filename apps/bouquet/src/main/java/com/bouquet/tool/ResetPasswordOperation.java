package com.bouquet.tool;

import com.bouquet.accounts.parts.AccountRecovery;
import com.bouquet.shared.FieldReason;
import com.bouquet.shared.InputCheck;
import com.bouquet.shared.Limits;
import com.bouquet.shared.OperatorKind;
import java.util.List;

/** パスワードを再設定します（BR32.1）。種類とメールアドレスは引数、新しいパスワードは標準入力の 2 行です。 */
@ToolBean
class ResetPasswordOperation implements ToolOperation {

  private final AccountRecovery recovery;

  ResetPasswordOperation(AccountRecovery recovery) {
    this.recovery = recovery;
  }

  @Override
  public String name() {
    return "resetPassword";
  }

  @Override
  public List<String> parameters() {
    return List.of("kind", "email");
  }

  @Override
  public Outcome execute(ToolArguments arguments, ToolInput input) {
    InputCheck check = new InputCheck();
    String email = check.text("email", arguments.value("email"), Limits.EMAIL_LENGTH);
    OperatorKind kind = kindOf(arguments.value("kind"), check);
    return Outcomes.unlessInvalid(check, () -> reset(kind, email, input));
  }

  private Outcome reset(OperatorKind kind, String email, ToolInput input) {
    PasswordLines.Entered entered = PasswordLines.read(input);
    if (entered.isWrong()) {
      return Outcomes.invalid(entered.errors());
    }
    return Outcomes.of(
        recovery.resetPassword(kind, email, entered.password()),
        accountId -> Outcome.done("account=" + accountId, "アカウントの番号: " + accountId));
  }

  private static OperatorKind kindOf(String text, InputCheck check) {
    return switch (text.strip()) {
      case "customer" -> OperatorKind.CUSTOMER;
      case "staff" -> OperatorKind.STAFF;
      default -> {
        check.reject("kind", text.isBlank() ? FieldReason.EMPTY : FieldReason.FORMAT);
        yield OperatorKind.CUSTOMER;
      }
    };
  }
}
