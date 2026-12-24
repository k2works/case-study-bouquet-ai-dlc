package com.bouquet.tool;

import com.bouquet.accounts.parts.NewStaff;
import com.bouquet.accounts.parts.StaffAdministration;
import com.bouquet.shared.FieldError;
import com.bouquet.shared.FieldReason;
import com.bouquet.shared.Role;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** スタッフを追加します（BR31.1）。氏名、メールアドレス、役割は引数、パスワードは標準入力の 2 行です。 */
@ToolBean
class AddStaffOperation implements ToolOperation {

  private static final String ROLES = "roles";

  private final StaffAdministration administration;

  AddStaffOperation(StaffAdministration administration) {
    this.administration = administration;
  }

  @Override
  public String name() {
    return "addStaff";
  }

  @Override
  public List<String> parameters() {
    return List.of("name", "email", ROLES);
  }

  @Override
  public Outcome execute(ToolArguments arguments, ToolInput input) {
    Set<Role> roles = EnumSet.noneOf(Role.class);
    for (String text : arguments.value(ROLES).split(",", -1)) {
      if (!text.isBlank() && !addRole(roles, text.strip())) {
        return Outcomes.invalid(List.of(new FieldError(ROLES, FieldReason.FORMAT)));
      }
    }
    PasswordLines.Entered entered = PasswordLines.read(input);
    if (entered.isWrong()) {
      return Outcomes.invalid(entered.errors());
    }
    NewStaff staff =
        new NewStaff(arguments.value("name"), arguments.value("email"), roles, entered.password());
    return Outcomes.of(
        administration.add(staff),
        staffId -> Outcome.done("staff=" + staffId, "スタッフの番号: " + staffId));
  }

  private static boolean addRole(Set<Role> roles, String text) {
    return Arrays.stream(Role.values())
        .filter(role -> role.name().equals(text))
        .findFirst()
        .map(roles::add)
        .isPresent();
  }
}
