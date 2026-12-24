package com.bouquet.tool;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.bouquet.testing.TestPostgres;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.slf4j.LoggerFactory;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Environment;

/**
 * 道具の入口を、同じプロセスで動かすための土台です。画面のアプリとは別の、道具の入口の Spring を 1 つだけ起動して使い回し、標準入力、標準出力、ログを差し替えて確かめます。
 *
 * <p>データベースは、テストの PostgreSQL にそのままつなぎます。
 */
final class ToolSession {

  private static ToolSession instance;

  private final ConfigurableApplicationContext context;
  private final ToolCommands commands;

  private ToolSession(ConfigurableApplicationContext context) {
    this.context = context;
    this.commands = context.getBean(ToolCommands.class);
  }

  /** 起動した道具の入口の Spring です。構造を確かめるために使います。 */
  ConfigurableApplicationContext context() {
    return context;
  }

  /** 道具の入口を、まだ起動していなければ起動します。 */
  static synchronized ToolSession of(Environment environment) {
    if (instance == null) {
      Map<String, Object> settings = new TreeMap<>();
      for (String name : new String[] {"url", "username", "password"}) {
        settings.put(
            "spring.datasource." + name,
            environment.getRequiredProperty("spring.datasource." + name));
      }
      settings.put(TestPostgres.LOGIN_FAILURE_KEY_SETTING, TestPostgres.LOGIN_FAILURE_KEY);
      instance = new ToolSession(ToolMain.open(settings));
    }
    return instance;
  }

  /** 標準入力の中身と引数を渡して 1 回動かし、終了の状態、標準出力、ログを集めます。 */
  Run run(String standardInput, String... arguments) {
    ByteArrayOutputStream output = new ByteArrayOutputStream();
    ListAppender<ILoggingEvent> logs = new ListAppender<>();
    Logger root = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
    logs.start();
    root.addAppender(logs);
    try (PrintStream out = new PrintStream(output, true, StandardCharsets.UTF_8)) {
      int exit =
          commands.run(
              arguments,
              new ByteArrayInputStream(standardInput.getBytes(StandardCharsets.UTF_8)),
              out);
      return new Run(exit, output.toString(StandardCharsets.UTF_8), List.copyOf(logs.list));
    } finally {
      root.detachAppender(logs);
    }
  }

  /**
   * 1 回の結果です。
   *
   * @param exit 終了の状態
   * @param standardOutput 標準出力に出した全文
   * @param events ログの全部（骨組みのものも含む）
   */
  record Run(int exit, String standardOutput, List<ILoggingEvent> events) {

    /** 標準出力の行です。 */
    List<String> lines() {
      return standardOutput.lines().toList();
    }

    /** 標準出力の最初の行です。 */
    String resultLine() {
      return lines().isEmpty() ? "" : lines().getFirst();
    }

    /** ログの文章を、行ごとに並べたものです。 */
    List<String> logLines() {
      return events.stream().map(ILoggingEvent::getFormattedMessage).toList();
    }

    /** 標準出力とログを、1 つの文字にしたものです。値が出ていないことの確かめに使います。 */
    String everything() {
      return standardOutput
          + "\n"
          + String.join("\n", logLines())
          + events.stream()
              .filter(event -> event.getThrowableProxy() != null)
              .map(event -> event.getThrowableProxy().getMessage())
              .reduce("", (a, b) -> a + "\n" + b);
    }
  }
}
