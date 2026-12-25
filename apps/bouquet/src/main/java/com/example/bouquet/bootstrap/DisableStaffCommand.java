package com.example.bouquet.bootstrap;

import com.example.bouquet.shared.InputText;
import com.example.bouquet.shared.operationlog.OperationLog;
import com.example.bouquet.staffaccess.application.StaffAccess;
import com.example.bouquet.staffaccess.application.StaffChangeResult;

/** スタッフの利用を停止する、管理用のコマンド（W43）。再開のコマンドは置かない（BR36.3）。 */
final class DisableStaffCommand {

  private static final String OPERATION = "disableStaff";

  private final Terminal terminal;
  private final StaffAccess staffAccess;
  private final OperationLog operationLog;

  DisableStaffCommand(Terminal terminal, StaffAccess staffAccess, OperationLog operationLog) {
    this.terminal = terminal;
    this.staffAccess = staffAccess;
    this.operationLog = operationLog;
  }

  /** 尋ねて、名前を入れ直してもらって確かめてから停止する。停止できたかを返す。 */
  boolean run() {
    if (!terminal.isInteractive()) {
      terminal.show("この端末では、打った文字を隠せないため、停止しませんでした。ふつうの端末の画面から動かしてください。");
      return false;
    }
    String loginName = InputText.strip(terminal.ask("ログイン名: "));
    String again =
        terminal.ask(loginName + " の利用を停止します。停止すると、ログインできなくなります。続けるときは、ログイン名をもう一度入れてください: ");
    if (!loginName.equals(InputText.strip(again))) {
      terminal.show("入れ直した名前が違うため、停止しませんでした。何も変わっていません。");
      return false;
    }
    String operationId = operationLog.begin();
    try {
      return report(staffAccess.disableStaff(loginName), loginName);
    } catch (RuntimeException fault) {
      operationLog.fault(OPERATION, fault);
      terminal.show("停止できませんでした。何も変わっていません。もう一度動かしてください。問い合わせの番号：" + operationId);
      return false;
    } finally {
      operationLog.end();
    }
  }

  private boolean report(StaffChangeResult result, String loginName) {
    if (result instanceof StaffChangeResult.Done) {
      operationLog.done(OPERATION);
      terminal.show("利用を停止しました。ログイン名: " + loginName + "。この人のログイン中の状態は、すべて終わりました。");
      return true;
    }
    // 停止には入力の誤りがないので、ほかはない名前だけ
    operationLog.commandRefused(OPERATION, OperationLog.CommandRefusal.NOT_FOUND);
    terminal.show(StaffCommandTexts.NOT_FOUND);
    return false;
  }
}
