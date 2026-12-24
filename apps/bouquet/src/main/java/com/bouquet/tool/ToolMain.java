package com.bouquet.tool;

import com.bouquet.shared.EventLog;
import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.springframework.boot.Banner;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.MapPropertySource;

/**
 * 手順書の道具の起動です。Gradle のタスクが、画面のアプリとは別のプロセスとして動かします（NFR5.39）。
 *
 * <p>Web のサーバーは起こさず、ポートも開きません。表の変更（Flyway）は動かしません。起動の中で出た例外は、ここの 1 か所で受け、{@code 結果: 故障}
 * を標準出力に出して、終了の状態 2 で終わります。
 */
public final class ToolMain {

  /** 表の変更を動かさず、道具の入口を有効にし、ロックの待ちを 4 秒で打ち切ります（NFR8.61）。ほかの設定より先に効かせます。 */
  private static final Map<String, Object> FIXED_SETTINGS =
      Map.of(
          ToolBean.SETTING,
          "true",
          "spring.flyway.enabled",
          "false",
          "spring.datasource.hikari.data-source-properties.options",
          "-c statement_timeout=5000 -c lock_timeout=4000");

  private static final int EXIT_FAULT = 2;

  private ToolMain() {}

  /** プログラムの入口です。引数は、操作の名前と、-P の値です。 */
  public static void main(String[] arguments) {
    // 端末の設定によらず、日本語をそのまま出す
    PrintStream out =
        new PrintStream(new FileOutputStream(FileDescriptor.out), true, StandardCharsets.UTF_8);
    System.exit(run(arguments, System.in, out));
  }

  /**
   * 道具の入口を起こして 1 回動かし、閉じます。
   *
   * @return 終了の状態。成功 0、断り 1、故障 2
   */
  static int run(String[] arguments, InputStream standardInput, PrintStream out) {
    ConfigurableApplicationContext context;
    try {
      context = open(Map.of());
    } catch (RuntimeException | LinkageError failure) {
      EventLog.fault("startup", failure);
      ToolCommands.printFault(out);
      return EXIT_FAULT;
    }
    try (context) {
      return context.getBean(ToolCommands.class).run(arguments, standardInput, out);
    }
  }

  /**
   * 道具の入口の Spring を起こします。画面のアプリの動いているプロファイルに、{@code tool} を足します。
   *
   * @param settings 設定を足す（接続先など）。固定の設定のほうが優先する
   */
  public static ConfigurableApplicationContext open(Map<String, Object> settings) {
    // 操作の引数は、Spring の引数として渡さない（値が記録に出ないように）
    return new SpringApplicationBuilder(ToolConfiguration.class)
        .web(WebApplicationType.NONE)
        .bannerMode(Banner.Mode.OFF)
        .logStartupInfo(false)
        .profiles("tool")
        .properties(settings)
        .initializers(context ->
            context
                .getEnvironment()
                .getPropertySources()
                .addFirst(new MapPropertySource("bouquet-tool", FIXED_SETTINGS)))
        .run();
  }
}
