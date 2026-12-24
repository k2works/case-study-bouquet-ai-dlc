package com.bouquet.tool;

import com.bouquet.accounts.parts.AccountRecovery;
import com.bouquet.shared.FieldError;
import com.bouquet.shared.FieldReason;
import com.bouquet.shared.InputCheck;
import com.bouquet.shared.Limits;
import java.util.List;
import java.util.Optional;

/**
 * 得意先の本人かどうかを、登録済みの氏名と電話番号と比べます（BR32.2）。メールアドレスは引数、氏名と電話番号は標準入力の 2 行です。
 *
 * <p>一致したかどうかだけを返します。どれが違うかは言いません。登録済みの値は、出力にもログにも出しません。
 */
@ToolBean
class VerifyCustomerOperation implements ToolOperation {

  private final AccountRecovery recovery;

  VerifyCustomerOperation(AccountRecovery recovery) {
    this.recovery = recovery;
  }

  @Override
  public String name() {
    return "verifyCustomer";
  }

  @Override
  public List<String> parameters() {
    return List.of("email");
  }

  @Override
  public Outcome execute(ToolArguments arguments, ToolInput input) {
    InputCheck check = new InputCheck();
    String email = check.text("email", arguments.value("email"), Limits.EMAIL_LENGTH);
    return Outcomes.unlessInvalid(check, () -> verify(email, input));
  }

  private Outcome verify(String email, ToolInput input) {
    Optional<String> name = input.line();
    Optional<String> phone = name.isEmpty() ? Optional.empty() : input.line();
    if (name.isEmpty() || phone.isEmpty()) {
      String missing = name.isEmpty() ? "name" : "phone";
      return Outcomes.invalid(List.of(new FieldError(missing, FieldReason.EMPTY)));
    }
    return Outcomes.of(
        recovery.verifyCustomer(email, name.get(), phone.get()),
        matched -> Outcome.done("", "照合: " + (matched ? "一致した" : "一致しない")));
  }
}
