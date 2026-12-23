package com.bouquet.ordering.internal;

import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

/**
 * 表の変更（V6）が止まったときの 2 つの操作の入口です。Gradle の操作から動かします。
 *
 * <p>Spring を起動すると、止まっている表の変更が先に動くので、使いません。つなぐ先は手元の開発用だけで、変える方法は用意しません。
 */
public final class OrderingRepairCommand {

  private static final String DEVELOPMENT_DATABASE = "jdbc:postgresql://127.0.0.1:55432/bouquet";
  private static final String USER = "bouquet";
  private static final String PASSWORD_SETTING = "BOUQUET_DB_PASSWORD";

  private OrderingRepairCommand() {}

  public static void main(String[] arguments) {
    // 端末の設定によらず、日本語をそのまま出す
    PrintStream out =
        new PrintStream(new FileOutputStream(FileDescriptor.out), true, StandardCharsets.UTF_8);
    System.exit(run(out, arguments));
  }

  private static int run(PrintStream out, String... arguments) {
    Properties settings = new Properties();
    settings.setProperty("user", USER);
    settings.setProperty("password", System.getenv().getOrDefault(PASSWORD_SETTING, ""));
    settings.setProperty("connectTimeout", "3");
    settings.setProperty("loginTimeout", "3");
    settings.setProperty("socketTimeout", "6");
    try (Connection connection = DriverManager.getConnection(DEVELOPMENT_DATABASE, settings)) {
      return OrderingRepair.run(connection, out, arguments);
    } catch (SQLException failure) {
      out.println(OrderingRepair.textOf(failure));
      return 1;
    }
  }
}
