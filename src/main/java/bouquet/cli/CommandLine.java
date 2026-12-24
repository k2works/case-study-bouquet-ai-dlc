package bouquet.cli;

import bouquet.shared.InputNormalizer;
import bouquet.shared.Result;
import bouquet.shared.StartupException;
import bouquet.shared.logging.OperationNumber;
import java.io.PrintStream;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;

/**
 * この PC で人が動かす命令の受け口。
 *
 * <p>画面は起動せず、待ち受けもしない。できたことは out に、できなかった理由は err に示す。
 */
public final class CommandLine {
  public static final int DONE = 0;
  public static final int FAILED = 1;
  public static final int WRONG_USAGE = 2;

  private static final Logger LOG = LoggerFactory.getLogger(CommandLine.class);

  private static final String USAGE =
      """
      使い方:
        migrate [--pending]                        表を作る、または変える。--pending は残りの数だけを示す
        create-admin <担当者ID> <氏名>             最初の管理者を作る
        reset-admin-password <担当者ID>            管理者の仮のパスワードを出し直す
        check-data add <単品コード> [--from 日付]  確認用のデータを入れる
        check-data remove <単品コード>             確認用のデータを消す
        check-orders                               受注と使用予定のずれを数える（読むだけ）
      """;

  private final Class<?> application;
  private final List<String> settings;
  private final PrintStream out;
  private final PrintStream err;

  /**
   * 動かす命令。
   *
   * @param user 保存場所の使い手（app か owner）
   * @param checkSchema 表の版を確かめてから動かすか
   */
  private record Command(
      String name,
      String user,
      boolean checkSchema,
      Function<CommandActions, Result<String>> action) {}

  /**
   * @param application 起動する仕組み
   * @param settings 環境変数より先に使う設定（名前=値）
   */
  public CommandLine(
      Class<?> application, List<String> settings, PrintStream out, PrintStream err) {
    this.application = application;
    this.settings = List.copyOf(settings);
    this.out = out;
    this.err = err;
  }

  /**
   * 命令を 1 つ動かす。
   *
   * @return 終わりの番号。できたら 0
   */
  public int run(String... arguments) {
    Optional<Command> command;
    try {
      command = parse(List.of(arguments));
    } catch (DateTimeException e) {
      err.print("日付は 2026-04-01 の形で指定してください。\n");
      return WRONG_USAGE;
    }
    if (command.isEmpty()) {
      err.print(USAGE);
      return WRONG_USAGE;
    }
    MDC.put(OperationNumber.KEY, OperationNumber.create());
    try {
      return start(command.get());
    } finally {
      MDC.remove(OperationNumber.KEY);
    }
  }

  private static Optional<Command> parse(List<String> arguments) {
    if (arguments.isEmpty()) {
      return Optional.empty();
    }
    var name = arguments.getFirst();
    var values = arguments.subList(1, arguments.size());
    return Optional.ofNullable(
        switch (name) {
          case "migrate" -> migrate(values);
          case "create-admin" ->
              values.size() != 2
                  ? null
                  : new Command(
                      name,
                      "app",
                      true,
                      actions ->
                          actions.createAdmin(
                              InputNormalizer.staffId(values.get(0)),
                              InputNormalizer.text(values.get(1))));
          case "reset-admin-password" ->
              values.size() != 1
                  ? null
                  : new Command(
                      name,
                      "app",
                      true,
                      actions ->
                          actions.resetAdminPassword(InputNormalizer.staffId(values.getFirst())));
          case "check-data" -> checkData(values);
          case "check-orders" ->
              values.isEmpty() ? new Command(name, "app", true, CommandActions::checkOrders) : null;
          default -> null;
        });
  }

  private static Command migrate(List<String> values) {
    if (values.isEmpty()) {
      return new Command("migrate", "owner", false, CommandActions::migrate);
    }
    return values.equals(List.of("--pending"))
        ? new Command("migrate --pending", "owner", false, CommandActions::countPending)
        : null;
  }

  /** 増減の記録を消せるのは表の持ち主だけなので、2 つとも持ち主として動かす。 */
  private static Command checkData(List<String> values) {
    var isAdd = !values.isEmpty() && values.getFirst().equals("add");
    var isRemove = !values.isEmpty() && values.getFirst().equals("remove");
    if (isRemove && values.size() == 2) {
      var itemCode = InputNormalizer.code(values.get(1));
      return new Command(
          "check-data remove", "owner", true, actions -> actions.removeCheckData(itemCode));
    }
    var hasDate = values.size() == 4 && values.get(2).equals("--from");
    if (isAdd && (values.size() == 2 || hasDate)) {
      var itemCode = InputNormalizer.code(values.get(1));
      var date =
          hasDate ? Optional.of(LocalDate.parse(values.get(3))) : Optional.<LocalDate>empty();
      return new Command(
          "check-data add", "owner", true, actions -> actions.addCheckData(itemCode, date));
    }
    return null;
  }

  private int start(Command command) {
    var properties = new ArrayList<String>();
    settings.forEach(setting -> properties.add("--" + setting));
    properties.add("--bouquet.database.user=" + command.user());
    properties.add("--bouquet.database.check-schema=" + command.checkSchema());
    // 命令の画面には、命令の結果だけを出す。記録はファイルに残る。
    properties.add("--logging.threshold.console=OFF");
    try (var context =
        new SpringApplicationBuilder(application)
            .web(WebApplicationType.NONE)
            .run(properties.toArray(String[]::new))) {
      return perform(command, context.getBean(CommandActions.class));
    } catch (RuntimeException e) {
      // 起動の失敗は、Spring Boot が記録に残している。
      return explain(e);
    }
  }

  private int perform(Command command, CommandActions actions) {
    Result<String> result;
    try {
      result = command.action().apply(actions);
    } catch (RuntimeException e) {
      LOG.atError()
          .addKeyValue("event", "command.failed")
          .addKeyValue("command", command.name())
          .setCause(e)
          .log("命令を終えられませんでした。");
      return explain(e);
    }
    var status = result.isDone() ? DONE : FAILED;
    LOG.atInfo()
        .addKeyValue("event", "command.completed")
        .addKeyValue("command", command.name())
        .addKeyValue("status", status)
        .addKeyValue("refusal", result.isDone() ? null : result.refusal().reason())
        .log("命令が終わりました。");
    if (result.isDone()) {
      out.print(result.value());
    } else {
      err.print(CommandActions.explain(result.refusal()));
    }
    return status;
  }

  private int explain(RuntimeException failure) {
    err.print(
        StartupException.messageIn(failure)
            .orElse("うまくいきませんでした。何も変わっていません。番号: " + MDC.get(OperationNumber.KEY)));
    err.print("\n");
    return FAILED;
  }
}
