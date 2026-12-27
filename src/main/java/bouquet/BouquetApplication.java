package bouquet;

import bouquet.cli.CommandLine;
import bouquet.shared.StartupException;
import java.util.List;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnNotWebApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

/** 仕組みの入口。 */
@SpringBootConfiguration
// 担当者は accounts が確かめるため、Spring Security の既定の利用者を作らない。
@EnableAutoConfiguration(exclude = UserDetailsServiceAutoConfiguration.class)
@ComponentScan({
  "bouquet.shared",
  "bouquet.operationlog",
  "bouquet.accounts",
  "bouquet.catalog",
  "bouquet.stockplanning",
  "bouquet.purchasing",
  "bouquet.ordering",
  "bouquet.privacy",
  // デモ環境のための部品。プロファイル demo で画面を動かすときだけ働く。
  "bouquet.demo"
})
public class BouquetApplication {

  /** serve で画面を動かす。ほかは、この PC の命令として動かして終わる。 */
  public static void main(String[] arguments) {
    if (arguments.length == 1 && arguments[0].equals("serve")) {
      serve();
      return;
    }
    var commandLine = new CommandLine(BouquetApplication.class, List.of(), System.out, System.err);
    System.exit(commandLine.run(arguments));
  }

  private static void serve() {
    try {
      SpringApplication.run(BouquetApplication.class);
    } catch (RuntimeException e) {
      System.err.println(StartupException.messageIn(e).orElse("起動できませんでした。logs/ の記録で理由を確かめてください。"));
      System.exit(CommandLine.FAILED);
    }
  }

  /** 画面の部品。命令を動かすときは使わない。 */
  @Configuration
  @ConditionalOnWebApplication
  @ComponentScan({"bouquet.web", "bouquet.staffweb", "bouquet.customerweb"})
  static class Screens {}

  /** 命令の部品。画面を動かすときは使わない。 */
  @Configuration
  @ConditionalOnNotWebApplication
  @ComponentScan("bouquet.cli")
  static class Commands {}
}
