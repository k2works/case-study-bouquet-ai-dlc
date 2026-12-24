package com.bouquet.tool;

import com.bouquet.accounts.parts.StaffAdministration;
import com.bouquet.shared.InputCheck;
import com.bouquet.shared.Limits;
import java.util.List;

/** スタッフを停止します（BR31.2、BR31.3）。標準入力は読みません。 */
@ToolBean
class DeactivateStaffOperation implements ToolOperation {

  private final StaffAdministration administration;

  DeactivateStaffOperation(StaffAdministration administration) {
    this.administration = administration;
  }

  @Override
  public String name() {
    return "deactivateStaff";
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
        check,
        () ->
            Outcomes.of(
                administration.deactivate(email),
                staffId -> Outcome.done("staff=" + staffId, "スタッフの番号: " + staffId)));
  }
}
