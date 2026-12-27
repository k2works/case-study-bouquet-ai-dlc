package bouquet.cli;

import bouquet.accounts.Accounts;
import bouquet.accounts.TemporaryPassword;
import bouquet.operationlog.NewEntry;
import bouquet.operationlog.OperationLog;
import bouquet.privacy.PrivacyProtection;
import bouquet.privacy.backup.AdvisoryLock;
import bouquet.privacy.backup.BackupKind;
import bouquet.privacy.backup.BackupResult;
import bouquet.privacy.backup.BackupService;
import bouquet.privacy.calculation.RestoreGuards;
import bouquet.shared.Actor;
import bouquet.shared.BusinessCalendar;
import bouquet.shared.FieldError;
import bouquet.shared.JapaneseText;
import bouquet.shared.Refusal;
import bouquet.shared.Result;
import bouquet.shared.database.DatabaseMigration;
import bouquet.shared.database.DatabaseProperties;
import bouquet.shared.database.DatabaseSettings;
import bouquet.shared.database.Transactions;
import bouquet.stockplanning.CheckData;
import bouquet.stockplanning.CheckDataCounts;
import java.time.LocalDate;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** 命令ですること。できたときは、命令の画面に示す文を返す。 */
@Component
class CommandActions {
  private static final String ADMIN_NOT_FOUND = "admin-not-found";
  private static final String BACKUP_PASSWORD_MISSING = "backup-password-missing";
  private static final String BUSY = "busy";
  private static final String RESTORE_NOT_FINISHED = "restore-not-finished";
  private static final String RESTORE_REFUSED = "restore-refused";
  private static final String RESTORE_IMPORT_FAILED = "restore-import-failed";
  private static final String DAILY_FAILED = "daily-failed";
  private static final String ROLLBACK_BLOCKED = "rollback-blocked";
  private static final String BACKUP_FAILED = "backup-failed";

  private final DataSource dataSource;
  private final String backupPassword;
  private final Accounts accounts;
  private final CheckData checkData;
  private final CheckOrders checkOrders;
  private final OperationLog operationLog;
  private final Transactions transactions;
  private final BusinessCalendar calendar;
  private final DatabaseProperties database;
  private final BackupService backups;
  private final PrivacyProtection privacy;

  CommandActions(
      PrivacyProtection privacy,
      DatabaseProperties database,
      BackupService backups,
      DataSource dataSource,
      @Value("${bouquet.database.backup-password:}") String backupPassword,
      Accounts accounts,
      CheckData checkData,
      CheckOrders checkOrders,
      OperationLog operationLog,
      Transactions transactions,
      BusinessCalendar calendar) {
    this.dataSource = dataSource;
    this.backupPassword = backupPassword;
    this.accounts = accounts;
    this.checkData = checkData;
    this.checkOrders = checkOrders;
    this.operationLog = operationLog;
    this.transactions = transactions;
    this.calendar = calendar;
    this.database = database;
    this.backups = backups;
    this.privacy = privacy;
  }

  // ---- 表の変更 ----

  Result<String> migrate() {
    var count = new DatabaseMigration(dataSource, backupPassword).migrate();
    return Result.done(count == 0 ? "表の変更はありません。\n" : "表の変更を %d件 行いました。\n".formatted(count));
  }

  Result<String> countPending() {
    return Result.done(new DatabaseMigration(dataSource).countPending() + "\n");
  }

  // ---- 管理者 ----

  Result<String> createAdmin(String staffId, String name) {
    return accounts
        .createFirstAdmin(Actor.system("create-admin"), staffId, name)
        .then(issued -> Result.done("最初の管理者を作りました。\n" + show(issued)));
  }

  Result<String> resetAdminPassword(String staffId) {
    var result = accounts.reissueAdminPassword(Actor.system("reset-admin-password"), staffId);
    return result.isDone()
        ? Result.done("仮のパスワードを出し直しました。前のパスワードとログインは使えません。\n" + show(result.value()))
        : Result.refused(ADMIN_NOT_FOUND);
  }

  /** 仮のパスワードを示す、ただ 1 つの場所。記録には渡さない。 */
  private static String show(TemporaryPassword issued) {
    return """
    担当者ID: %s
    仮のパスワード: %s
    使える期限: %s まで（24時間）
    仮のパスワードは、この画面にだけ示します。入った後に、新しいパスワードを決めてください。
    """
        .formatted(
            issued.staffId(),
            issued.password().reveal(),
            JapaneseText.dateTime(issued.expiresAt()));
  }

  // ---- 確認用のデータ ----

  Result<String> addCheckData(String itemCode, Optional<LocalDate> from) {
    var actor = Actor.system("check-data add");
    var baseDate = from.orElseGet(calendar::today);
    return record(
            actor,
            "check-data.added",
            itemCode,
            "確認用のデータを入れた",
            () -> checkData.add(actor, itemCode, baseDate))
        .then(counts -> {
          var notices =
              checkData.differencesFromSource(itemCode, baseDate).stream()
                  .map(reason -> "お知らせ: " + reason + "\n")
                  .collect(Collectors.joining());
          return Result.done(notices + "確認用のデータを入れました: " + show(counts));
        });
  }

  Result<String> removeCheckData(String itemCode) {
    var actor = Actor.system("check-data remove");
    return record(
            actor,
            "check-data.removed",
            itemCode,
            "確認用のデータを消した",
            () -> checkData.remove(actor, itemCode))
        .then(counts -> Result.done("確認用のデータを消しました: " + show(counts)));
  }

  /** データの変更と、操作の記録を、1 つのまとまりで確定する（BR7.1）。 */
  private Result<CheckDataCounts> record(
      Actor actor,
      String operationKind,
      String itemCode,
      String content,
      Supplier<Result<CheckDataCounts>> change) {
    return transactions.runChangingStock(
        actor,
        () -> {
          var result = change.get();
          if (result.isDone()) {
            operationLog.appendEntry(actor, NewEntry.of(operationKind, "item", itemCode, content));
          }
          return result;
        });
  }

  private static String show(CheckDataCounts counts) {
    return "入荷分 %d件、使用予定 %d件、入荷予定 %d件\n"
        .formatted(counts.lots(), counts.plannedUses(), counts.plannedArrivals());
  }

  // ---- 控え ----

  /** 手で控えを取る（種類 manual）。勧告ロックを取れなければ、案内して終わる。 */
  Result<String> backup(boolean force) {
    return backup(BackupKind.MANUAL, force);
  }

  /** 控えを取る。上げる前の控え（upgrade）だけは、持ち主の使い手で動かす（まだ控えを読む使い手がない版から上げるため。 命令は持ち主の使い手で起動している）。 */
  Result<String> backup(BackupKind kind, boolean force) {
    DatabaseSettings credentials;
    if (kind.usesOwner()) {
      credentials = database.settings();
    } else {
      if (backupPassword.isBlank()) {
        return Result.refused(BACKUP_PASSWORD_MISSING);
      }
      credentials =
          new DatabaseSettings(database.settings().url(), DatabaseSettings.BACKUP, backupPassword);
    }
    var lock = AdvisoryLock.tryAcquire(database.settings());
    if (lock.isEmpty()) {
      return Result.refused(BUSY);
    }
    try (var held = lock.get()) {
      var result = backups.create(kind, credentials, held, force);
      return switch (result) {
        case BackupResult.Created created ->
            Result.done("控えを作りました: " + created.manifest().name() + "\n");
        case BackupResult.Skipped skipped -> Result.done("今日の控えがあるため、作りませんでした。\n");
        case BackupResult.Failed failed -> Result.refused(BACKUP_FAILED, failed.reason());
      };
    }
  }

  /** 1 日 1 回の処理を手で動かす。 */
  Result<String> daily() {
    return privacy.runDaily();
  }

  /** 前の版に戻してよいかを確かめる（読むだけ）。 */
  Result<String> rollbackCheck() {
    return privacy.rollbackCheck();
  }

  /** 控えの取り込み（持ち主の使い手で動かす）。成功のあとは、続けて restore-redo を動かす。 */
  Result<String> restoreImport(String backupName, RestoreGuards.Options options) {
    var report = privacy.restoreImport(backupName, options, database.settings());
    if (!report.refusals().isEmpty()) {
      return Result.refused(RESTORE_REFUSED, String.join("\n", report.refusals()));
    }
    if (!report.succeeded()) {
      return Result.refused(RESTORE_IMPORT_FAILED, report.failure());
    }
    var text = new StringBuilder("控えを取り込みました: ").append(report.backupName()).append('\n');
    if (report.safetyCopyName() != null) {
      text.append("戻す前の写し: ").append(report.safetyCopyName()).append('\n');
    }
    report.warnings().forEach(warning -> text.append("お知らせ: ").append(warning).append('\n'));
    return Result.done(text.toString());
  }

  /** 戻した後の消し直しと確かめ。すべて成功したときだけ、休止を終える。 */
  Result<String> restoreRedo() {
    var report = privacy.redoAfterRestore();
    if (!report.succeeded()) {
      return Result.refused(RESTORE_NOT_FINISHED, String.join("\n", report.failedChecks()));
    }
    var text = new StringBuilder("戻しました。\n");
    text.append("戻した控え: ").append(report.backupName()).append('\n');
    if (report.safetyCopyName() != null) {
      text.append("戻す前の写し: ").append(report.safetyCopyName()).append('\n');
    }
    text.append("消し直した得意先: ").append(report.erasedAgain()).append(" 件\n");
    report.warnings().forEach(warning -> text.append("お知らせ: ").append(warning).append('\n'));
    return Result.done(text.toString());
  }

  // ---- 受注と使用予定のずれ ----

  Result<String> checkOrders() {
    return checkOrders.run();
  }

  // ---- 断り ----

  /** 断った理由の文。 */
  static String explain(Refusal refusal) {
    return switch (refusal.reason()) {
      case Refusal.INVALID_INPUT ->
          refusal.fieldErrors().stream()
              .map(FieldError::message)
              .collect(Collectors.joining("\n", "", "\n"));
      case Accounts.ADMIN_EXISTS ->
          """
          管理者がすでにいるため、作りませんでした。入れないときは、仮のパスワードを出し直す命令を使ってください。
            ./bouquet reset-admin-password <担当者ID>
          """;
      case CheckOrders.GAP -> "受注と使用予定にずれがあります（出荷日が今日以降のもの）:\n" + refusal.details();
      case ADMIN_NOT_FOUND -> "使える管理者の中に、その担当者IDがありません。\n";
      case BACKUP_PASSWORD_MISSING -> "控えを取る使い手のパスワード（DB_BACKUP_PASSWORD）がありません。\n";
      case RESTORE_NOT_FINISHED ->
          "戻した後の確かめが終わっていません。休止のままです。\n"
              + refusal.details()
              + "\n直してから、./bouquet restore --continue をもう一度行ってください。\n";
      case RESTORE_REFUSED -> "戻しませんでした。何も変えていません。\n" + refusal.details() + "\n";
      case RESTORE_IMPORT_FAILED ->
          "控えの取り込みが終わっていません（" + refusal.details() + "）。印は restoring のままです。同じ命令をもう一度行ってください。\n";
      case DAILY_FAILED -> "1 日 1 回の処理で、失敗した段があります。\n" + refusal.details();
      case ROLLBACK_BLOCKED -> "前の版に戻せません。\n" + refusal.details() + "\n";
      case BUSY -> "ほかの処理が動いています。しばらくしてからもう一度行ってください。\n";
      case BACKUP_FAILED -> "控えを作れませんでした（" + refusal.details() + "）。業務は止まっていません。\n";
      case CheckData.REAL_DATA_EXISTS -> "この単品には本物のデータがあるため、入れませんでした。確認用の単品を登録して使ってください。\n";
      case Refusal.NOT_FOUND -> "単品が見つかりません。\n";
      default -> "できませんでした: " + refusal.reason() + "\n";
    };
  }
}
