package com.example.bouquet.bootstrap;

import com.example.bouquet.inventory.application.Inventory;
import com.example.bouquet.inventory.application.LotInput;
import com.example.bouquet.inventory.application.StockSaveResult;
import com.example.bouquet.ordering.application.OrderChannel;
import com.example.bouquet.ordering.application.OrderCheckResult;
import com.example.bouquet.ordering.application.OrderInput;
import com.example.bouquet.ordering.application.Ordering;
import com.example.bouquet.ordering.application.PlacementResult;
import com.example.bouquet.productcatalog.application.BouquetInput;
import com.example.bouquet.productcatalog.application.BouquetView;
import com.example.bouquet.productcatalog.application.CatalogSaveResult;
import com.example.bouquet.productcatalog.application.ProductCatalog;
import com.example.bouquet.shared.JapanClock;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;

/** 速さを測るための架空のデータを、決めたフォルダーに作る（PD5）。 */
public final class PerfSeed {

  /** 花材の数。 */
  public static final int MATERIALS = 100;

  /** 受注の件数。 */
  public static final int ORDERS = 1_000;

  /** 今日から 7 日間に出荷する受注の件数。 */
  public static final int ORDERS_IN_SEVEN_DAYS = 400;

  private static final int PAST_ORDERS = 200;
  private static final int BOUQUETS = 20;
  private static final int STOCK_AGE_DAYS = 30;

  private final ProductCatalog catalog;
  private final Inventory inventory;
  private final Ordering ordering;
  private final OffsetDateTime now;
  private final LocalDate today;

  private PerfSeed(AnnotationConfigApplicationContext context) {
    catalog = context.getBean(ProductCatalog.class);
    inventory = context.getBean(Inventory.class);
    ordering = context.getBean(Ordering.class);
    now = context.getBean(JapanClock.class).now();
    today = now.toLocalDate();
  }

  /** 花材 100 種類、受注 1,000 件を入れる。在庫の 3 分の 1 は、30 日前に入力したことにする。 */
  public static void insert(Path varDir) {
    try (AnnotationConfigApplicationContext context =
        StaffSeed.open(varDir, ResetConfiguration.class)) {
      PerfSeed seed = new PerfSeed(context);
      new DatabaseSchema(context.getBean(JdbcClient.class)).rebuild(seed::insertAll);
    }
  }

  /** 保存してある受注の番号。アプリを止めてから調べる。 */
  public static List<String> orderNumbers(Path varDir) {
    try (AnnotationConfigApplicationContext context =
        StaffSeed.open(varDir, ResetConfiguration.class)) {
      return context
          .getBean(JdbcClient.class)
          .sql("SELECT order_number FROM orders")
          .query(String.class)
          .list();
    }
  }

  private void insertAll() {
    List<String> materialIds = new ArrayList<>();
    for (int number = 1; number <= MATERIALS; number++) {
      materialIds.add(saved(catalog.registerMaterial("架空の花材 " + number, "5")).materialId());
    }
    List<String> bouquetIds = new ArrayList<>();
    for (int number = 0; number < BOUQUETS; number++) {
      bouquetIds.add(addBouquet(number, materialIds));
    }
    for (int number = 0; number < MATERIALS; number++) {
      addStock(materialIds.get(number), number % 3 == 0 ? now.minusDays(STOCK_AGE_DAYS) : now);
    }
    for (int number = 0; number < ORDERS; number++) {
      addOrder(bouquetIds.get(number % BOUQUETS), shippingDate(number));
    }
  }

  /** 花束ごとに違う花材を 5 種類ずつ使い、100 種類のすべてに出庫予定があるようにする。 */
  private String addBouquet(int number, List<String> materialIds) {
    List<BouquetInput.Line> recipe =
        materialIds.subList(number * 5, number * 5 + 5).stream()
            .map(materialId -> new BouquetInput.Line(materialId, "3"))
            .toList();
    CatalogSaveResult<BouquetView> result =
        catalog.registerBouquet(new BouquetInput("架空の花束 " + (number + 1), "5500", recipe, true));
    return saved(result).bouquetId();
  }

  private void addStock(String materialId, OffsetDateTime countedAt) {
    List<LotInput> lots = new ArrayList<>();
    for (int daysAgo = 0; daysAgo < 3; daysAgo++) {
      lots.add(new LotInput(countedAt.toLocalDate().minusDays(daysAgo).toString(), "50"));
    }
    require(
        inventory.replaceStock(materialId, lots, 0, countedAt) instanceof StockSaveResult.Saved);
  }

  /** 先に 7 日間の分、次に過ぎた 30 日間の分、残りは 7 日後から 22 日間に、順に振り分ける。 */
  private LocalDate shippingDate(int number) {
    if (number < ORDERS_IN_SEVEN_DAYS) {
      return today.plusDays(number % 7);
    }
    if (number < ORDERS_IN_SEVEN_DAYS + PAST_ORDERS) {
      return today.minusDays(1 + number % STOCK_AGE_DAYS);
    }
    return today.plusDays(7 + number % 22);
  }

  /** 出荷日の 5 日前に注文したことにする。先の日なら、今注文したことにする。 */
  private void addOrder(String bouquetId, LocalDate shippingDate) {
    OffsetDateTime orderedAt =
        shippingDate.isBefore(today.plusDays(5))
            ? shippingDate.minusDays(5).atTime(now.toOffsetTime())
            : now;
    OrderInput input =
        new OrderInput(
            bouquetId,
            shippingDate.plusDays(1).toString(),
            new OrderInput.RecipientInput("見本 一郎", "架空県見本市 1-2-3", "000-0000-0000"),
            "",
            new OrderInput.CustomerInput("見本 花子", "000-0000-0001", ""));
    require(
        ordering.checkOrder(input, orderedAt) instanceof OrderCheckResult.Ok checked
            && ordering.placeOrder(
                    input,
                    checked.quote(),
                    UUID.randomUUID().toString(),
                    OrderChannel.WEB,
                    orderedAt)
                instanceof PlacementResult.Placed);
  }

  private static <T> T saved(CatalogSaveResult<T> result) {
    require(result instanceof CatalogSaveResult.Saved<T>);
    return ((CatalogSaveResult.Saved<T>) result).item();
  }

  private static void require(boolean accepted) {
    if (!accepted) {
      throw new IllegalStateException("測るためのデータが、登録の決まりに合いません");
    }
  }
}
