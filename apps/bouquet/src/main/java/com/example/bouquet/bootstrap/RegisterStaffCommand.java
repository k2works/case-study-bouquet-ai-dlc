package com.example.bouquet.bootstrap;

import com.example.bouquet.shared.FieldError;
import com.example.bouquet.shared.JapanClock;
import com.example.bouquet.shared.SecretText;
import com.example.bouquet.shared.operationlog.OperationLog;
import com.example.bouquet.staffaccess.application.RegistrationResult;
import com.example.bouquet.staffaccess.application.StaffAccess;
import java.util.Map;

/** スタッフを登録する、管理用のコマンド（W1）。 */
final class RegisterStaffCommand {

  private static final String OPERATION = "registerStaff";

  private static final Map<String, String> FIELD_NAMES =
      Map.of("loginName", "ログイン名", "displayName", "表示する名前", "password", "パスワード");

  private final Terminal terminal;
  private final StaffAccess staffAccess;
  private final JapanClock clock;
  private final OperationLog operationLog;

  RegisterStaffCommand(
      Terminal terminal, StaffAccess staffAccess, JapanClock clock, OperationLog operationLog) {
    this.terminal = terminal;
    this.staffAccess = staffAccess;
    this.clock = clock;
    this.operationLog = operationLog;
  }

  /** 尋ねて登録する。登録できたかを返す。 */
  boolean run() {
    if (!terminal.isInteractive()) {
      terminal.show("この端末では、打った文字を隠せないため、登録しませんでした。ふつうの端末の画面から動かしてください。");
      return false;
    }
    String loginName = terminal.ask("ログイン名: ");
    String displayName = terminal.ask("表示する名前: ");
    SecretText password = terminal.askHidden("パスワード（12 文字以上。打った文字は出ません）: ");
    String operationId = operationLog.begin();
    try {
      RegistrationResult result =
          staffAccess.registerStaff(loginName, displayName, password, clock.now());
      return report(result, loginName);
    } catch (RuntimeException fault) {
      operationLog.fault(OPERATION, fault);
      terminal.show("登録できませんでした。何も変わっていません。もう一度動かしてください。問い合わせの番号：" + operationId);
      return false;
    } finally {
      operationLog.end();
    }
  }

  private boolean report(RegistrationResult result, String loginName) {
    return switch (result) {
      case RegistrationResult.Registered _ -> {
        operationLog.done(OPERATION);
        terminal.show("スタッフを登録しました。ログイン名: " + loginName.strip());
        yield true;
      }
      case RegistrationResult.InvalidInput invalid -> {
        operationLog.commandRefused(OPERATION, OperationLog.CommandRefusal.INVALID_INPUT);
        terminal.show("登録しませんでした。次の点を直して、もう一度動かしてください。");
        invalid.errors().forEach(error -> terminal.show("- " + describe(error)));
        yield false;
      }
      case RegistrationResult.AlreadyExists _ -> {
        operationLog.commandRefused(OPERATION, OperationLog.CommandRefusal.ALREADY_EXISTS);
        terminal.show("同じログイン名のスタッフがすでにいます。何も変わっていません。別の名前にしてください。");
        yield false;
      }
    };
  }

  /** 入力の誤りを、直し方の文にする。再設定のコマンドとも同じ文を使う。 */
  static String describe(FieldError error) {
    String name = FIELD_NAMES.get(error.field());
    return switch (error.kind()) {
      case REQUIRED -> name + "を入力してください";
      case TOO_SHORT -> name + "は " + error.limit().orElseThrow() + " 文字以上にしてください";
      default -> throw new IllegalArgumentException("スタッフの登録にはない誤りの種類です: " + error.kind());
    };
  }
}
