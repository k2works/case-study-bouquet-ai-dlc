package com.example.bouquet.bootstrap;

import com.example.bouquet.shared.JapanClock;
import com.example.bouquet.shared.operationlog.OperationLog;
import com.example.bouquet.staffaccess.application.StaffAccess;
import java.util.List;

/**
 * 管理用の 3 つのコマンド（register-staff、reset-password、disable-staff）を、決めた答えで動かす。ほかの包みの画面の試験から、
 * 画面のアプリと同じ受け取る側に向けて使う。データのファイルは動いているアプリが開いているので、別の JVM のコマンドは使えない。
 */
public final class StaffCommandRunner {

  private final StaffAccess staffAccess;
  private final JapanClock clock;

  public StaffCommandRunner(StaffAccess staffAccess, JapanClock clock) {
    this.staffAccess = staffAccess;
    this.clock = clock;
  }

  /** 登録し、示した文を返す。 */
  public List<String> register(String loginName, String displayName, String password) {
    FakeTerminal terminal = new FakeTerminal(true, loginName, displayName, password);
    new RegisterStaffCommand(terminal, staffAccess, clock, new OperationLog()).run();
    return terminal.shown;
  }

  /** パスワードを再設定し、示した文を返す。 */
  public List<String> resetPassword(String loginName, String password) {
    FakeTerminal terminal = new FakeTerminal(true, loginName, password, password);
    new ResetPasswordCommand(terminal, staffAccess, clock, new OperationLog()).run();
    return terminal.shown;
  }

  /** 利用を止め、示した文を返す。 */
  public List<String> disable(String loginName) {
    FakeTerminal terminal = new FakeTerminal(true, loginName, loginName);
    new DisableStaffCommand(terminal, staffAccess, new OperationLog()).run();
    return terminal.shown;
  }
}
