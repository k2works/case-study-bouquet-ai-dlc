package com.bouquet.tool;

import com.bouquet.ordering.parts.ErasedCustomer;
import com.bouquet.ordering.parts.PersonalDataErasure;
import com.bouquet.shared.InputCheck;
import com.bouquet.shared.Limits;
import java.util.List;
import java.util.stream.Collectors;

/** 会員の個人情報と、その会員の全受注の個人情報を消します（BR33）。戻せません。標準入力は読みません。 */
@ToolBean
class EraseCustomerOperation implements ToolOperation {

  private final PersonalDataErasure erasure;

  EraseCustomerOperation(PersonalDataErasure erasure) {
    this.erasure = erasure;
  }

  @Override
  public String name() {
    return "eraseCustomer";
  }

  @Override
  public List<String> parameters() {
    return List.of("email");
  }

  @Override
  public Outcome execute(ToolArguments arguments, ToolInput input) {
    InputCheck check = new InputCheck();
    String email = check.text("email", arguments.value("email"), Limits.EMAIL_LENGTH);
    return Outcomes.unlessInvalid(
        check, () -> Outcomes.of(erasure.eraseCustomer(email), EraseCustomerOperation::erased));
  }

  private static Outcome erased(ErasedCustomer erased) {
    String numbers =
        erased.orderNumbers().isEmpty()
            ? "なし"
            : erased.orderNumbers().stream().map(String::valueOf).collect(Collectors.joining(","));
    return Outcome.done(
        "customer=" + erased.customerId() + " orderCount=" + erased.orderNumbers().size(),
        "会員の番号: " + erased.customerId(),
        "受注: " + numbers);
  }
}
