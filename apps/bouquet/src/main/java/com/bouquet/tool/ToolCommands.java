package com.bouquet.tool;

import com.bouquet.shared.EventLog;
import java.io.InputStream;
import java.io.PrintStream;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.MDC;

/**
 * 道具の入口です。操作の名前で処理を選び、引数と標準入力を渡し、結果を出力に変えます（BR37.1、NFR8.60）。
 *
 * <p>結果の行（{@code 結果: ...}）を、標準出力のいちばん最初に出します。想定外の故障は、ここの 1 か所で受け、ログに残して、故障として終わります。
 */
@ToolBean
public class ToolCommands {

  private static final String REQUEST_ID = "requestId";
  private static final int EXIT_DONE = 0;
  private static final int EXIT_REFUSED = 1;
  private static final int EXIT_FAULT = 2;

  /** 問い合わせ番号は、36 進数の 6 桁です。 */
  private static final long REQUEST_ID_LIMIT = 36L * 36 * 36 * 36 * 36 * 36;

  private static final long REQUEST_ID_LOWER = 36L * 36 * 36 * 36 * 36;

  private final Map<String, ToolOperation> operations;

  ToolCommands(List<ToolOperation> operations) {
    this.operations =
        operations.stream()
            .collect(Collectors.toUnmodifiableMap(ToolOperation::name, Function.identity()));
  }

  /**
   * 1 回の操作を行い、結果を out に出します。
   *
   * @param arguments 操作の名前と、-P の値
   * @return 終了の状態。成功 0、断り 1、故障 2
   */
  public int run(String[] arguments, InputStream standardInput, PrintStream out) {
    String id =
        Long.toString(
            ThreadLocalRandom.current().nextLong(REQUEST_ID_LOWER, REQUEST_ID_LIMIT),
            Character.MAX_RADIX);
    try (var _ = MDC.putCloseable(REQUEST_ID, id)) {
      ToolOperation operation = arguments.length == 0 ? null : operations.get(arguments[0]);
      if (operation == null) {
        return finish(out, "-", Outcomes.usage("操作の名前が誤りです。使える名前: " + names()));
      }
      String[] given = Arrays.copyOfRange(arguments, 1, arguments.length);
      if (given.length != operation.parameters().size()) {
        return finish(
            out,
            operation.name(),
            Outcomes.usage("引数の数が合いません。この操作の引数: " + String.join("、", operation.parameters())));
      }
      return finish(out, operation.name(), attempt(operation, given, standardInput));
    }
  }

  /** 結果の行の前に何も出さないために、故障の文章もここから出します。 */
  static void printFault(PrintStream out) {
    out.println("結果: 故障");
    out.println("実行できませんでした。何も変わっていないか、もう一度実行して確かめてください。");
    out.println("改善しないときは、手順書の「うまくいかないとき」を見てください。");
  }

  private Outcome attempt(ToolOperation operation, String[] given, InputStream standardInput) {
    try {
      return operation.execute(
          new ToolArguments(operation.parameters(), given), new ToolInput(standardInput));
    } catch (RuntimeException failure) {
      EventLog.fault(operation.name(), failure);
      return new Outcome.Fault();
    }
  }

  private static int finish(PrintStream out, String operation, Outcome outcome) {
    switch (outcome) {
      case Outcome.Done done -> {
        ToolLog.succeeded(operation, done.log());
        out.println("結果: 成功");
        done.body().forEach(out::println);
        return EXIT_DONE;
      }
      case Outcome.Refused refused -> {
        ToolLog.refused(operation, refused.reason(), refused.log());
        out.println("結果: 断り：" + refused.reason());
        refused.body().forEach(out::println);
        return EXIT_REFUSED;
      }
      case Outcome.Fault _ -> {
        printFault(out);
        return EXIT_FAULT;
      }
    }
  }

  private String names() {
    return operations.keySet().stream().sorted().collect(Collectors.joining("、"));
  }
}
