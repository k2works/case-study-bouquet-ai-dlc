package com.example.bouquet.bootstrap;

import com.example.bouquet.shared.JapanClock;
import com.example.bouquet.shared.SecretText;
import com.example.bouquet.shared.operationlog.OperationLog;
import com.example.bouquet.staffaccess.application.StaffAccess;
import com.example.bouquet.staffaccess.application.StaffChangeResult;

/** スタッフのパスワードを再設定する、管理用のコマンド（W42）。パスワードは引数で受け取らない（BR36.4）。 */
final class ResetPasswordCommand {

  private static final String OPERATION = "resetPassword";

  private final Terminal terminal;
  private final StaffAccess staffAccess;
  private final JapanClock clock;
  private final OperationLog operationLog;

  ResetPasswordCommand(
      Terminal terminal, StaffAccess staffAccess, JapanClock clock, OperationLog operationLog) {
    this.terminal = terminal;
    this.staffAccess = staffAccess;
    this.clock = clock;
    this.operationLog = operationLog;
  }

  /** 尋ねて再設定する。再設定できたかを返す。 */
  boolean run() {
    if (!terminal.isInteractive()) {
      terminal.show("この端末では、打った文字を隠せないため、再設定しませんでした。ふつうの端末の画面から動かしてください。");
      return false;
    }
    String loginName = terminal.ask("ログイン名: ");
    SecretText password = terminal.askHidden("新しいパスワード（12 文字以上。打った文字は出ません）: ");
    SecretText again = terminal.askHidden("もう一度、新しいパスワード: ");
    if (!password.reveal().equals(again.reveal())) {
      terminal.show("2 回のパスワードが違うため、再設定しませんでした。何も変わっていません。");
      return false;
    }
    String operationId = operationLog.begin();
    try {
      return report(staffAccess.resetPassword(loginName, password, clock.now()), loginName);
    } catch (RuntimeException fault) {
      operationLog.fault(OPERATION, fault);
      terminal.show("再設定できませんでした。何も変わっていません。もう一度動かしてください。問い合わせの番号：" + operationId);
      return false;
    } finally {
      operationLog.end();
    }
  }

  private boolean report(StaffChangeResult result, String loginName) {
    return switch (result) {
      case StaffChangeResult.Done done -> {
        operationLog.done(OPERATION);
        terminal.show("パスワードを再設定しました。ログイン名: " + loginName.strip() + "。この人のログイン中の状態は、すべて終わりました。");
        if (!done.active()) {
          terminal.show("利用を停止しているため、ログインはできません。");
        }
        yield true;
      }
      case StaffChangeResult.NotFound _ -> {
        operationLog.commandRefused(OPERATION, OperationLog.CommandRefusal.NOT_FOUND);
        terminal.show(StaffCommandTexts.NOT_FOUND);
        yield false;
      }
      case StaffChangeResult.InvalidInput invalid -> {
        operationLog.commandRefused(OPERATION, OperationLog.CommandRefusal.INVALID_INPUT);
        terminal.show("再設定しませんでした。次の点を直して、もう一度動かしてください。");
        invalid
            .errors()
            .forEach(error -> terminal.show("- " + RegisterStaffCommand.describe(error)));
        yield false;
      }
    };
  }
}
