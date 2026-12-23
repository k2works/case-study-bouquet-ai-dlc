package bouquet.accounts;

import bouquet.shared.FieldErrors;
import bouquet.shared.Result;
import java.util.regex.Pattern;

/** 担当者 ID と氏名の決まり（BR3.1、BR11.2）。 */
final class StaffRules {
  private static final String STAFF_ID_FIELD = "staffId";
  private static final Pattern STAFF_ID = Pattern.compile("[a-z0-9-]{1,20}");
  private static final int MAX_NAME = 50;

  private StaffRules() {}

  static boolean isStaffId(String value) {
    return STAFF_ID.matcher(value).matches();
  }

  static void checkStaffId(FieldErrors errors, String staffId) {
    if (!isStaffId(staffId)) {
      errors.add(STAFF_ID_FIELD, "半角の英字、数字、ハイフンで、20文字までで入れてください。");
    }
  }

  static void checkName(FieldErrors errors, String name) {
    errors.requireText("name", name, MAX_NAME, "氏名を入れてください。");
  }

  /** 停止中の人も含めて、同じ担当者 ID がある。 */
  static <T> Result<T> staffIdTaken() {
    var errors = new FieldErrors();
    errors.add(STAFF_ID_FIELD, "この担当者IDは使われています。");
    return errors.toResult();
  }
}
