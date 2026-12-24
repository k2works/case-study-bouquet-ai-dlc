package bouquet.cli;

import bouquet.accounts.Accounts;
import bouquet.accounts.TemporaryPassword;
import bouquet.operationlog.NewEntry;
import bouquet.operationlog.OperationLog;
import bouquet.shared.Actor;
import bouquet.shared.BusinessCalendar;
import bouquet.shared.FieldError;
import bouquet.shared.JapaneseText;
import bouquet.shared.Refusal;
import bouquet.shared.Result;
import bouquet.shared.database.DatabaseMigration;
import bouquet.shared.database.Transactions;
import bouquet.stockplanning.CheckData;
import bouquet.stockplanning.CheckDataCounts;
import java.time.LocalDate;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import javax.sql.DataSource;
import org.springframework.stereotype.Component;

/** 命令ですること。できたときは、命令の画面に示す文を返す。 */
@Component
class CommandActions {
  private static final String ADMIN_NOT_FOUND = "admin-not-found";

  private final DataSource dataSource;
  private final Accounts accounts;
  private final CheckData checkData;
  private final CheckOrders checkOrders;
  private final OperationLog operationLog;
  private final Transactions transactions;
  private final BusinessCalendar calendar;

  CommandActions(
      DataSource dataSource,
      Accounts accounts,
      CheckData checkData,
      CheckOrders checkOrders,
      OperationLog operationLog,
      Transactions transactions,
      BusinessCalendar calendar) {
    this.dataSource = dataSource;
    this.accounts = accounts;
    this.checkData = checkData;
    this.checkOrders = checkOrders;
    this.operationLog = operationLog;
    this.transactions = transactions;
    this.calendar = calendar;
  }

  // ---- 表の変更 ----

  Result<String> migrate() {
    var count = new DatabaseMigration(dataSource).migrate();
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
      case CheckData.REAL_DATA_EXISTS -> "この単品には本物のデータがあるため、入れませんでした。確認用の単品を登録して使ってください。\n";
      case Refusal.NOT_FOUND -> "単品が見つかりません。\n";
      default -> "できませんでした: " + refusal.reason() + "\n";
    };
  }
}
