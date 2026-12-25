package com.example.bouquet.bootstrap;

import com.example.bouquet.TestPasswords;
import com.example.bouquet.inventory.application.ArrivalInput;
import com.example.bouquet.inventory.application.Inventory;
import com.example.bouquet.inventory.application.LotInput;
import com.example.bouquet.ordering.application.OrderChannel;
import com.example.bouquet.ordering.application.OrderCheckResult;
import com.example.bouquet.ordering.application.OrderInput;
import com.example.bouquet.ordering.application.Ordering;
import com.example.bouquet.ordering.application.PlacementResult;
import com.example.bouquet.productcatalog.application.CatalogSaveResult;
import com.example.bouquet.productcatalog.application.MaterialView;
import com.example.bouquet.productcatalog.application.ProductCatalog;
import com.example.bouquet.shared.JapanClock;
import com.example.bouquet.shared.SecretText;
import com.example.bouquet.staffaccess.application.StaffAccess;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.jdbc.core.simple.JdbcClient;

/** 管理用のコマンドの組み立てを試験から使い、アプリを動かす前にスタッフを登録する。 */
public final class StaffSeed {

  /** 架空のデータの受注の件数。今日以降が 4 件、過去が 3 件（RD46）。次の受注番号は、この続きになる。 */
  public static final int SAMPLE_ORDERS = 7;

  private static final OffsetDateTime REGISTERED_AT =
      OffsetDateTime.parse("2026-12-19T12:00:00+09:00");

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

  /** 作り直しのコマンドと同じ架空のデータを入れる。花束は 4 つで、「出す」のは 2 つ、受注は {@link #SAMPLE_ORDERS} 件。 */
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

  /**
   * 「出す」の最初の花束で、決めた日に出荷する架空の受注を、決めた数だけ確定し、受注番号を返す（U5 の画面の試験）。
   *
   * @param shippingDays 今日から出荷日までの日数。負なら過去
   * @param recipientName 届け先の名前
   */
  public static List<String> placeOrders(
      Path varDir, int shippingDays, int count, String recipientName) {
    try (AnnotationConfigApplicationContext context = open(varDir, ResetConfiguration.class)) {
      Ordering ordering = context.getBean(Ordering.class);
      String bouquetId =
          context.getBean(ProductCatalog.class).listListedBouquets().getFirst().bouquetId();
      LocalDate delivery =
          context.getBean(JapanClock.class).now().toLocalDate().plusDays(shippingDays + 1L);
      OffsetDateTime orderedAt =
          delivery.minusDays(10).atTime(10, 0).atOffset(ZoneOffset.ofHours(9));
      OrderInput input =
          new OrderInput(
              bouquetId,
              delivery.toString(),
              new OrderInput.RecipientInput(recipientName, "架空県見本市 1-2-3", "000-0000-0000"),
              "",
              new OrderInput.CustomerInput("見本 太郎", "000-0000-0000", ""));
      List<String> numbers = new ArrayList<>();
      for (int i = 0; i < count; i++) {
        OrderCheckResult.Ok checked = (OrderCheckResult.Ok) ordering.checkOrder(input, orderedAt);
        PlacementResult.Placed placed =
            (PlacementResult.Placed)
                ordering.placeOrder(
                    input,
                    checked.quote(),
                    UUID.randomUUID().toString(),
                    OrderChannel.WEB,
                    orderedAt);
        numbers.add(placed.orderNumber());
      }
      return numbers;
    }
  }

  /** 番号付きの架空のスタッフ（{@code prefix-01} から）をまとめて登録し、ログイン名とパスワードの組を、番号の順に返す（Q10）。 パスワードはファイルに書かない。 */
  public static Map<String, String> registerMany(Path varDir, String prefix, int count) {
    Map<String, String> passwords = new LinkedHashMap<>();
    try (AnnotationConfigApplicationContext context = open(varDir)) {
      StaffAccess staffAccess = context.getBean(StaffAccess.class);
      for (int number = 1; number <= count; number++) {
        String loginName = "%s-%02d".formatted(prefix, number);
        String password = TestPasswords.random(16);
        staffAccess.registerStaff(
            loginName, "架空 " + loginName, SecretText.of(password), REGISTERED_AT);
        passwords.put(loginName, password);
      }
    }
    return passwords;
  }

  /** 架空のスタッフの利用を止める（Q10）。 */
  public static void disable(Path varDir, String loginName) {
    try (AnnotationConfigApplicationContext context = open(varDir)) {
      context.getBean(StaffAccess.class).disableStaff(loginName);
    }
  }

  /** 架空のスタッフを登録し、乱数で作ったパスワードを返す。 */
  public static String register(Path varDir, String loginName, String displayName) {
    String password = TestPasswords.random(16);
    try (AnnotationConfigApplicationContext context = open(varDir)) {
      context
          .getBean(StaffAccess.class)
          .registerStaff(loginName, displayName, SecretText.of(password), REGISTERED_AT);
    }
    return password;
  }
}
