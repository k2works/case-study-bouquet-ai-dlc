package com.example.bouquet.bootstrap;

import com.example.bouquet.shared.DemoMode;
import com.example.bouquet.shared.JapanClock;
import com.example.bouquet.shared.SecretText;
import com.example.bouquet.staffaccess.application.RegistrationResult;
import com.example.bouquet.staffaccess.application.StaffAccess;
import java.util.Optional;

/** デモ起動の準備。架空のデータで作り直し、架空のスタッフを登録する。 */
final class DemoStart {

  private DemoStart() {}

  /** デモの架空のスタッフを登録する。デモ起動にしてから呼ぶ。登録できなければ、起動を止める。 */
  static void registerStaff(StaffAccess staffAccess, JapanClock clock) {
    DemoMode.Login login = DemoMode.login().orElseThrow();
    RegistrationResult result =
        staffAccess.registerStaff(
            login.name(), DemoMode.DISPLAY_NAME, SecretText.of(login.secret()), clock.now());
    if (!(result instanceof RegistrationResult.Registered)) {
      throw new StartupProblem("デモのスタッフを登録できませんでした。");
    }
  }

  /** 置き場所が決めた番号（Heroku の PORT など）を、数字のときだけ返す。 */
  static Optional<String> portFrom(String given) {
    return given != null && given.strip().matches("[0-9]{1,5}")
        ? Optional.of(given.strip())
        : Optional.empty();
  }
}
