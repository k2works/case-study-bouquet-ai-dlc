package com.example.bouquet.bootstrap;

import com.example.bouquet.inventory.application.Inventory;
import com.example.bouquet.ordering.application.Ordering;
import com.example.bouquet.productcatalog.application.ProductCatalog;
import com.example.bouquet.shared.JapanClock;
import com.example.bouquet.shared.operationlog.OperationLog;
import com.example.bouquet.staffaccess.application.StaffAccess;
import java.nio.file.Path;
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

  /**
   * アプリを起動する。
   *
   * @param args 何もなければ画面のアプリ、{@code register-staff} ならスタッフの登録、{@code reset} なら作り直し
   */
  public static void main(String[] args) {
    try {
      switch (String.join(" ", args)) {
        case "" -> SpringApplication.run(BouquetApplication.class);
        case REGISTER_STAFF -> System.exit(registerStaff() ? 0 : 1);
        case RESET -> System.exit(reset() ? 0 : 1);
        default ->
            throw new StartupProblem(
                "使える指定は、" + REGISTER_STAFF + "（スタッフの登録）と " + RESET + "（作り直し）だけです。");
      }
    } catch (RuntimeException failure) {
      new OperationLog().fault("start", failure);
      System.out.println("起動できませんでした。" + StartupMessages.explain(failure));
      System.exit(1);
    }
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
              context.getBean(JapanClock.class),
              context.getBean(OperationLog.class))
          .run();
    }
  }

  /** 管理用のコマンドの組み立て。画面は起動しない。 */
  private static ConfigurableApplicationContext open(Class<?> configuration) {
    return new SpringApplicationBuilder(configuration).web(WebApplicationType.NONE).run();
  }
}
