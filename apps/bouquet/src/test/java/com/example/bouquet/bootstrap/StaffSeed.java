package com.example.bouquet.bootstrap;

import com.example.bouquet.TestPasswords;
import com.example.bouquet.inventory.application.Inventory;
import com.example.bouquet.ordering.application.Ordering;
import com.example.bouquet.productcatalog.application.ProductCatalog;
import com.example.bouquet.shared.JapanClock;
import com.example.bouquet.shared.SecretText;
import com.example.bouquet.staffaccess.application.StaffAccess;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.Map;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.jdbc.core.simple.JdbcClient;

/** 管理用のコマンドの組み立てを試験から使い、アプリを動かす前にスタッフを登録する。 */
public final class StaffSeed {

  private StaffSeed() {}

  /** コマンドと同じ組み立てを、決めたフォルダーで開く。 */
  static AnnotationConfigApplicationContext open(Path varDir) {
    return open(varDir, CommandConfiguration.class);
  }

  /** 決めた組み立てを、決めたフォルダーで開く。 */
  static AnnotationConfigApplicationContext open(Path varDir, Class<?> configuration) {
    AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
    context
        .getEnvironment()
        .getPropertySources()
        .addFirst(new MapPropertySource("test", Map.of("bouquet.var-dir", varDir.toString())));
    context.register(configuration);
    context.refresh();
    return context;
  }

  /** 作り直しのコマンドと同じ架空のデータを入れる。花束は 4 つで、「出す」のは 2 つ、受注は 4 件。 */
  public static void insertSampleData(Path varDir) {
    try (AnnotationConfigApplicationContext context = open(varDir, ResetConfiguration.class)) {
      SampleData sampleData =
          new SampleData(
              context.getBean(ProductCatalog.class),
              context.getBean(Inventory.class),
              context.getBean(Ordering.class));
      OffsetDateTime now = context.getBean(JapanClock.class).now();
      new DatabaseSchema(context.getBean(JdbcClient.class)).rebuild(() -> sampleData.insert(now));
    }
  }

  /** 架空のスタッフを登録し、乱数で作ったパスワードを返す。 */
  public static String register(Path varDir, String loginName, String displayName) {
    String password = TestPasswords.random(16);
    try (AnnotationConfigApplicationContext context = open(varDir)) {
      context
          .getBean(StaffAccess.class)
          .registerStaff(
              loginName,
              displayName,
              SecretText.of(password),
              OffsetDateTime.parse("2026-12-19T12:00:00+09:00"));
    }
    return password;
  }
}
