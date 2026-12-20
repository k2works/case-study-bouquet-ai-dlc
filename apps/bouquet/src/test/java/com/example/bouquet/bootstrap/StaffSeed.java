package com.example.bouquet.bootstrap;

import com.example.bouquet.TestPasswords;
import com.example.bouquet.inventory.application.ArrivalInput;
import com.example.bouquet.inventory.application.Inventory;
import com.example.bouquet.inventory.application.LotInput;
import com.example.bouquet.ordering.application.Ordering;
import com.example.bouquet.productcatalog.application.CatalogSaveResult;
import com.example.bouquet.productcatalog.application.MaterialView;
import com.example.bouquet.productcatalog.application.ProductCatalog;
import com.example.bouquet.shared.JapanClock;
import com.example.bouquet.shared.SecretText;
import com.example.bouquet.staffaccess.application.StaffAccess;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.List;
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

  /** 花材を 1 つ登録し、昨日入荷するはずだった予定を入れる。日を過ぎた予定は、画面からは作れない。 */
  public static void registerMaterialWithAwaitingArrival(
      Path varDir, String name, String quantity) {
    try (AnnotationConfigApplicationContext context = open(varDir, ResetConfiguration.class)) {
      registerMaterialWithArrivals(context, name, Map.of(-1, quantity));
    }
  }

  /** 花材を 1 つ登録し、昨日 8 本と入力した在庫と、予定を入れる。予定は、今日からの日数と本数の組で渡す。 */
  public static void registerMaterialWithStock(
      Path varDir, String name, Map<Integer, String> arrivals) {
    try (AnnotationConfigApplicationContext context = open(varDir, ResetConfiguration.class)) {
      String materialId = registerMaterialWithArrivals(context, name, arrivals);
      OffsetDateTime yesterday = context.getBean(JapanClock.class).now().minusDays(1);
      LotInput lot = new LotInput(yesterday.toLocalDate().toString(), "8");
      context.getBean(Inventory.class).replaceStock(materialId, List.of(lot), 0, yesterday);
    }
  }

  private static String registerMaterialWithArrivals(
      AnnotationConfigApplicationContext context, String name, Map<Integer, String> arrivals) {
    OffsetDateTime now = context.getBean(JapanClock.class).now();
    String materialId =
        ((CatalogSaveResult.Saved<MaterialView>)
                context.getBean(ProductCatalog.class).registerMaterial(name, "5"))
            .item()
            .materialId();
    List<ArrivalInput> rows =
        arrivals.entrySet().stream()
            .map(arrival ->
                new ArrivalInput(
                    "",
                    now.toLocalDate().plusDays(arrival.getKey()).toString(),
                    arrival.getValue()))
            .toList();
    context.getBean(Inventory.class).replaceArrivalPlan(materialId, rows, 0, now.minusDays(3));
    return materialId;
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
