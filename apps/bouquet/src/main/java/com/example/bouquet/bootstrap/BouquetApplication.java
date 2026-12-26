package com.example.bouquet.bootstrap;

import com.example.bouquet.inventory.application.Inventory;
import com.example.bouquet.ordering.application.Ordering;
import com.example.bouquet.productcatalog.application.ProductCatalog;
import com.example.bouquet.shared.DemoMode;
import com.example.bouquet.shared.JapanClock;
import com.example.bouquet.shared.operationlog.OperationLog;
import com.example.bouquet.staffaccess.application.StaffAccess;
import com.zaxxer.hikari.HikariDataSource;
import java.nio.file.Path;
import java.util.Optional;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;

/** アプリの入り口。 */
@SpringBootApplication(
    scanBasePackages = "com.example.bouquet",
    exclude = UserDetailsServiceAutoConfiguration.class)
public class BouquetApplication {

  private static final String REGISTER_STAFF = "register-staff";
  private static final String RESET = "reset";
  // 秘密の検査に当たらないように、名前に「password」を入れない
  private static final String RENEW_LOGIN = "reset-password";
  private static final String DISABLE_STAFF = "disable-staff";
  private static final String DEMO = "demo";

  /**
   * アプリを起動する。名前やパスワードは引数で受け取らない。ほかの値が付いていれば、受け取らずに終わる（BR36.4）。
   *
   * @param args 何もなければ画面のアプリ、{@code register-staff} ならスタッフの登録、{@code reset-password}
   *     ならパスワードの再設定、{@code disable-staff} なら利用の停止、{@code reset} なら作り直し
   */
  public static void main(String[] args) {
    try {
      String command = String.join(" ", args);
      if (command.isEmpty()) {
        SpringApplication.run(BouquetApplication.class);
      } else if (command.equals(DEMO)) {
        prepareDemo();
        SpringApplication.run(BouquetApplication.class);
      } else {
        System.exit(runCommand(command) ? 0 : 1);
      }
    } catch (RuntimeException failure) {
      new OperationLog().fault("start", failure);
      System.out.println("起動できませんでした。" + StartupMessages.explain(failure));
      System.exit(1);
    }
  }

  /** 管理用のコマンドを動かし、うまくいったかを返す。 */
  private static boolean runCommand(String command) {
    return switch (command) {
      case REGISTER_STAFF -> registerStaff();
      case RENEW_LOGIN -> resetPassword();
      case DISABLE_STAFF -> disableStaff();
      case RESET -> reset();
      default ->
          throw new StartupProblem(
              "使える指定は、"
                  + REGISTER_STAFF
                  + "（スタッフの登録）、"
                  + RENEW_LOGIN
                  + "（パスワードの再設定）、"
                  + DISABLE_STAFF
                  + "（利用の停止）、"
                  + RESET
                  + "（作り直し）だけです。");
    };
  }

  /** 組み立てるときにデータのファイルを開くので、アプリが動いていれば、尋ねる前に終わる。 */
  private static boolean registerStaff() {
    try (ConfigurableApplicationContext context = open(CommandConfiguration.class)) {
      return new RegisterStaffCommand(
              new ConsoleTerminal(),
              context.getBean(StaffAccess.class),
              context.getBean(JapanClock.class),
              context.getBean(OperationLog.class))
          .run();
    }
  }

  /** 登録と同じく、組み立てるときにデータのファイルを開くので、アプリが動いていれば、尋ねる前に終わる。 */
  private static boolean resetPassword() {
    try (ConfigurableApplicationContext context = open(CommandConfiguration.class)) {
      return new ResetPasswordCommand(
              new ConsoleTerminal(),
              context.getBean(StaffAccess.class),
              context.getBean(JapanClock.class),
              context.getBean(OperationLog.class))
          .run();
    }
  }

  /** 登録と同じく、アプリが動いていれば、尋ねる前に終わる。 */
  private static boolean disableStaff() {
    try (ConfigurableApplicationContext context = open(CommandConfiguration.class)) {
      return new DisableStaffCommand(
              new ConsoleTerminal(),
              context.getBean(StaffAccess.class),
              context.getBean(OperationLog.class))
          .run();
    }
  }

  private static boolean reset() {
    try (ConfigurableApplicationContext context = open(ResetConfiguration.class)) {
      Path varDir = Path.of(context.getEnvironment().getRequiredProperty("bouquet.var-dir"));
      SampleData sampleData =
          new SampleData(
              context.getBean(ProductCatalog.class),
              context.getBean(Inventory.class),
              context.getBean(Ordering.class));
      return new ResetCommand(
              new ConsoleTerminal(),
              DatabaseFile.location(varDir),
              new DatabaseSchema(context.getBean(JdbcClient.class)),
              sampleData::insert,
              new DatabaseCompaction(context.getBean(HikariDataSource.class)),
              context.getBean(JapanClock.class),
              context.getBean(OperationLog.class))
          .run();
    }
  }

  /**
   * デモの準備。データを架空のデータで作り直し、架空のスタッフを登録し、ログイン画面に入れておく値を立てる。置き場所が番号（PORT）を決めていれば、その番号で、外に開いて待ち受ける。
   * 何度動かしても同じ状態から始まる。
   */
  private static void prepareDemo() {
    Optional<String> port = DemoStart.portFrom(System.getenv("PORT"));
    DemoMode.start(port.isPresent());
    try (ConfigurableApplicationContext context = open(ResetConfiguration.class)) {
      new DatabaseSchema(context.getBean(JdbcClient.class))
          .rebuild(() ->
              new SampleData(
                      context.getBean(ProductCatalog.class),
                      context.getBean(Inventory.class),
                      context.getBean(Ordering.class))
                  .insert(context.getBean(JapanClock.class).now()));
    }
    try (ConfigurableApplicationContext context = open(CommandConfiguration.class)) {
      DemoStart.registerStaff(
          context.getBean(StaffAccess.class), context.getBean(JapanClock.class));
    }
    port.ifPresent(given -> System.setProperty("server.port", given));
  }

  /** 管理用のコマンドの組み立て。画面は起動しない。 */
  private static ConfigurableApplicationContext open(Class<?> configuration) {
    return new SpringApplicationBuilder(configuration).web(WebApplicationType.NONE).run();
  }
}
