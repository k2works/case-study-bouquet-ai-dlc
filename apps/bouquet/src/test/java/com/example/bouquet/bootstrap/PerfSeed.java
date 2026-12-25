package com.example.bouquet.bootstrap;

import com.example.bouquet.PerfPhotos;
import com.example.bouquet.inventory.application.ArrivalInput;
import com.example.bouquet.inventory.application.ArrivalPlanSaveResult;
import com.example.bouquet.inventory.application.Inventory;
import com.example.bouquet.inventory.application.LotInput;
import com.example.bouquet.inventory.application.StockSaveResult;
import com.example.bouquet.ordering.FullInputs;
import com.example.bouquet.ordering.application.OrderChannel;
import com.example.bouquet.ordering.application.OrderCheckResult;
import com.example.bouquet.ordering.application.OrderInput;
import com.example.bouquet.ordering.application.Ordering;
import com.example.bouquet.ordering.application.PlacementResult;
import com.example.bouquet.productcatalog.application.BouquetInput;
import com.example.bouquet.productcatalog.application.BouquetView;
import com.example.bouquet.productcatalog.application.CatalogSaveResult;
import com.example.bouquet.productcatalog.application.PhotoInput;
import com.example.bouquet.productcatalog.application.ProductCatalog;
import com.example.bouquet.shared.JapanClock;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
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

  /** 受注のうち、電話の受注にする割合の分母。10 件に 1 件を電話にし、1,000 件のうち 100 件にする（U8 の SC20、NFR2.23）。 */
  public static final int PHONE_EVERY = 10;

  /** ふつうの花材 1 種類の、入荷予定の行の数。 */
  public static final int ARRIVALS_PER_MATERIAL = 5;

  /** 行の多い花材の名前。在庫 20 行と、入荷予定 30 行を入れる（NFR2.5）。 */
  public static final String CROWDED_MATERIAL = "架空の花材 2";

  /** 行の多い花材の、在庫の行の数。 */
  public static final int CROWDED_LOTS = 20;

  /** 行の多い花材の、入荷予定の行の数。 */
  public static final int CROWDED_ARRIVALS = 30;

  /** 在庫推移を測るデータの、今日から 7 日間に出荷する受注の件数（U6 では 300 件以上）。 */
  public static final int PROJECTION_ORDERS_IN_SEVEN_DAYS = 350;

  /** 在庫推移を測るデータの、ふつうの花材 1 種類の在庫の行の数。 */
  public static final int PROJECTION_LOTS = 5;

  private static final int PROJECTION_PAST_ORDERS = 250;
  private static final int PROJECTION_DAYS = 30;
  private static final int LOTS_PER_MATERIAL = 3;
  private static final int CROWDED_NUMBER = 1;
  private static final int PAST_ORDERS = 200;

  /** 花束の数。すべて 5 MB 近くの写真と説明を持つ（U3 の「測るデータ」）。 */
  public static final int BOUQUETS = 50;

  /** 花束の構成の行の数の上限。花束ごとに 1 から 10 行にする。 */
  private static final int MOST_LINES = 10;

  private static final int STOCK_AGE_DAYS = 30;

  private final ProductCatalog catalog;
  private final Inventory inventory;
  private final Ordering ordering;
  private final JdbcClient client;
  private final OffsetDateTime now;
  private final LocalDate today;

  private PerfSeed(AnnotationConfigApplicationContext context) {
    catalog = context.getBean(ProductCatalog.class);
    inventory = context.getBean(Inventory.class);
    ordering = context.getBean(Ordering.class);
    client = context.getBean(JdbcClient.class);
    now = context.getBean(JapanClock.class).now();
    today = now.toLocalDate();
  }

  /** 花材 100 種類、受注 1,000 件と、すべての花材の在庫と入荷予定を入れる。在庫の 3 分の 1 は、30 日前に入力したことにする。 */
  public static void insert(Path varDir) {
    try (AnnotationConfigApplicationContext context =
        StaffSeed.open(varDir, ResetConfiguration.class)) {
      PerfSeed seed = new PerfSeed(context);
      new DatabaseSchema(context.getBean(JdbcClient.class)).rebuild(seed::insertAll);
    }
  }

  /**
   * 在庫推移を測るためのデータを入れる（U6 の「測るデータ」、PD12）。花材 100 種類のすべてを、決めた日数だけ前に入力したことにする。 在庫は花材ごとに 5 行で、行の多い花材だけ
   * 20 行。入荷予定は花材ごとに 5 行で 500 行。受注は 1,000 件で、在庫の入力日から 30 日間の最後の日までに散らし、今日から 7 日間に {@value
   * #PROJECTION_ORDERS_IN_SEVEN_DAYS} 件を入れる。
   */
  public static void insertForProjection(Path varDir, int stockAgeDays) {
    try (AnnotationConfigApplicationContext context =
        StaffSeed.open(varDir, ResetConfiguration.class)) {
      PerfSeed seed = new PerfSeed(context);
      new DatabaseSchema(context.getBean(JdbcClient.class))
          .rebuild(() -> seed.insertForProjection(stockAgeDays));
    }
  }

  private void insertForProjection(int stockAgeDays) {
    List<String> materialIds = new ArrayList<>();
    for (int number = 1; number <= MATERIALS; number++) {
      materialIds.add(saved(catalog.registerMaterial("架空の花材 " + number, "5")).materialId());
    }
    List<String> bouquetIds = new ArrayList<>();
    for (int number = 0; number < BOUQUETS; number++) {
      bouquetIds.add(addBouquet(number, materialIds));
    }
    for (int number = 0; number < MATERIALS; number++) {
      addStock(
          materialIds.get(number),
          now.minusDays(stockAgeDays),
          number == CROWDED_NUMBER ? CROWDED_LOTS : PROJECTION_LOTS);
      addArrivals(materialIds.get(number), ARRIVALS_PER_MATERIAL);
    }
    int later = ORDERS - PROJECTION_ORDERS_IN_SEVEN_DAYS - PROJECTION_PAST_ORDERS;
    List<String> orderNumbers = new ArrayList<>();
    for (int number = 0; number < ORDERS; number++) {
      LocalDate shippingDate;
      if (number < PROJECTION_ORDERS_IN_SEVEN_DAYS) {
        shippingDate = today.plusDays(number % 7);
      } else if (number < ORDERS - later) {
        shippingDate = today.minusDays(1 + number % stockAgeDays);
      } else {
        shippingDate = today.plusDays(7 + number % (PROJECTION_DAYS - 7));
      }
      orderNumbers.add(addOrder(bouquetIds.get(number % BOUQUETS), shippingDate, channel(number)));
    }
    cancel(client, orderNumbers);
  }

  /**
   * 過去に出荷した短い受注を、決めた件数だけ足す（U5 の SC15）。{@link #insert} のあとに使う。出荷日は昨日から 365
   * 日前までに散らし、受注番号は今の続きから配り、最後に配った番号の行も合わせる。 花束は一番小さい番号の受注と同じにし、必要な花材は 1 件に 1 行。1 つの問い合わせでまとめて書く。
   */
  public static void insertPastOrders(Path varDir, int count) {
    try (AnnotationConfigApplicationContext context =
        StaffSeed.open(varDir, ResetConfiguration.class)) {
      JdbcClient client = context.getBean(JdbcClient.class);
      OffsetDateTime now = context.getBean(JapanClock.class).now();
      int last =
          client.sql("SELECT last_number FROM order_number_counter").query(Integer.class).single();
      String model =
          client.sql("SELECT MIN(order_number) FROM orders").query(String.class).single();
      String number =
          "CASE WHEN CAST(:last AS INT) + r.X < 10000"
              + " THEN 'A-' || LPAD(CAST(CAST(:last AS INT) + r.X AS VARCHAR), 4, '0')"
              + " ELSE 'A-' || CAST(CAST(:last AS INT) + r.X AS VARCHAR) END";
      client
          .sql(
              """
              INSERT INTO orders (
                order_number, submission_key, channel, ordered_at, delivery_date, shipping_date,
                recipient_name, recipient_address, recipient_phone, message,
                customer_name, customer_phone, customer_email, bouquet_id, bouquet_name, price, status)
              SELECT %s, CAST(RANDOM_UUID() AS VARCHAR), o.channel,
                DATEADD(DAY, -(6 + MOD(r.X, 365)), CAST(:now AS TIMESTAMP(0) WITH TIME ZONE)),
                DATEADD(DAY, -MOD(r.X, 365), CAST(:today AS DATE)),
                DATEADD(DAY, -(1 + MOD(r.X, 365)), CAST(:today AS DATE)),
                '見本 太郎', '架空県見本市 1-2-3', '000-0000-0000', NULL,
                '見本 花子', '000-0000-0001', NULL, o.bouquet_id, o.bouquet_name, o.price, 'accepted'
              FROM SYSTEM_RANGE(1, CAST(:count AS INT)) r, orders o
              WHERE o.order_number = :model
              """
                  .formatted(number))
          .param("last", last)
          .param("now", now)
          .param("today", now.toLocalDate())
          .param("count", count)
          .param("model", model)
          .update();
      client
          .sql(
              """
              INSERT INTO required_material (order_number, material_id, quantity)
              SELECT %s, m.material_id, m.quantity
              FROM SYSTEM_RANGE(1, CAST(:count AS INT)) r,
                (SELECT material_id, quantity FROM required_material
                 WHERE order_number = :model ORDER BY material_id LIMIT 1) m
              """
                  .formatted(number))
          .param("last", last)
          .param("count", count)
          .param("model", model)
          .update();
      client
          .sql("UPDATE order_number_counter SET last_number = :number")
          .param("number", last + count)
          .update();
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

  /** 保存してある、取り消した受注の件数。アプリを止めてから調べる。 */
  public static long cancelledCount(Path varDir) {
    try (AnnotationConfigApplicationContext context =
        StaffSeed.open(varDir, ResetConfiguration.class)) {
      return context
          .getBean(JdbcClient.class)
          .sql("SELECT COUNT(*) FROM orders WHERE status = 'cancelled'")
          .query(Long.class)
          .single();
    }
  }

  /** 保存された受注の番号ごとの経路（web か phone）。 */
  public static Map<String, String> orderChannels(Path varDir) {
    try (AnnotationConfigApplicationContext context =
        StaffSeed.open(varDir, ResetConfiguration.class)) {
      Map<String, String> channels = new HashMap<>();
      context
          .getBean(JdbcClient.class)
          .sql("SELECT order_number, channel FROM orders")
          .query((row, index) -> Map.entry(row.getString(1), row.getString(2)))
          .list()
          .forEach(entry -> channels.put(entry.getKey(), entry.getValue()));
      return channels;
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
      boolean crowded = number == CROWDED_NUMBER;
      addStock(
          materialIds.get(number),
          number % 3 == 0 ? now.minusDays(STOCK_AGE_DAYS) : now,
          crowded ? CROWDED_LOTS : LOTS_PER_MATERIAL);
      addArrivals(materialIds.get(number), crowded ? CROWDED_ARRIVALS : ARRIVALS_PER_MATERIAL);
    }
    List<String> orderNumbers = new ArrayList<>();
    for (int number = 0; number < ORDERS; number++) {
      orderNumbers.add(
          addOrder(bouquetIds.get(number % BOUQUETS), shippingDate(number), channel(number)));
    }
    cancel(client, orderNumbers);
  }

  /** 花束ごとに 1 から 10 行の構成にし、続けて 2 種類ずつずらして、100 種類のすべてに出庫予定があるようにする。 */
  private String addBouquet(int number, List<String> materialIds) {
    int lines = 1 + number % MOST_LINES;
    List<BouquetInput.Line> recipe =
        IntStream.range(0, lines)
            .mapToObj(line -> materialIds.get((number * 2 + line) % MATERIALS))
            .map(materialId -> new BouquetInput.Line(materialId, "3"))
            .toList();
    PhotoInput photo =
        PhotoInput.replace(PerfPhotos.normalJpeg(), "架空の花束 " + (number + 1) + " の写真", false);
    CatalogSaveResult<BouquetView> result =
        catalog.registerBouquet(
            new BouquetInput("架空の花束 " + (number + 1), "5500", recipe, true, photo, ""));
    return saved(result).bouquetId();
  }

  /** 今日からの 7 日間に、順に振り分ける。 */
  private void addArrivals(String materialId, int rows) {
    List<ArrivalInput> arrivals = new ArrayList<>();
    for (int row = 0; row < rows; row++) {
      arrivals.add(new ArrivalInput("", today.plusDays(row % 7).toString(), "10"));
    }
    require(
        inventory.replaceArrivalPlan(materialId, arrivals, 0, now)
            instanceof ArrivalPlanSaveResult.Saved);
  }

  private void addStock(String materialId, OffsetDateTime countedAt, int rows) {
    List<LotInput> lots = new ArrayList<>();
    for (int daysAgo = 0; daysAgo < rows; daysAgo++) {
      lots.add(new LotInput(countedAt.toLocalDate().minusDays(daysAgo).toString(), "50"));
    }
    require(
        inventory.replaceStock(materialId, lots, 0, countedAt) instanceof StockSaveResult.Saved);
  }

  private LocalDate shippingDate(int number) {
    return shippingDate(number, today);
  }

  /** 先に 7 日間の分、次に過ぎた 30 日間の分、残りは 7 日後から 22 日間に、順に振り分ける。 */
  public static LocalDate shippingDate(int number, LocalDate today) {
    if (number < ORDERS_IN_SEVEN_DAYS) {
      return today.plusDays(number % 7);
    }
    if (number < ORDERS_IN_SEVEN_DAYS + PAST_ORDERS) {
      return today.minusDays(1 + number % STOCK_AGE_DAYS);
    }
    return today.plusDays(7 + number % 22);
  }

  /** 受注の経路。どの出荷日の内訳でも、10 件に 1 件が電話になる。 */
  public static OrderChannel channel(int number) {
    return number % PHONE_EVERY == 0 ? OrderChannel.PHONE : OrderChannel.WEB;
  }

  /**
   * 取り消した受注にするか（U9 の SC22、NFR2.25、PD41）。どの出荷日の内訳でも 10 件に 1 件を取り消し、1,000 件のうち 100 件にする。そのうち 10 件（100
   * 件に 1 件）は電話の受注。
   */
  public static boolean cancelled(int number) {
    if (number % PHONE_EVERY == PHONE_EVERY / 2) {
      return number % 100 != 95;
    }
    return number % 100 == 0;
  }

  /**
   * 決めた順の受注を、取り消した受注に変える。取り消しの決まりは出荷日の前日までしか通さないので、過ぎた受注も含めて SQL で 2 つの列だけを変える（表の形は変えない）。
   * 取り消した日時は、注文の 1 時間後にする。
   */
  public static void cancel(JdbcClient client, List<String> orderNumbers) {
    for (int number = 0; number < orderNumbers.size(); number++) {
      if (cancelled(number)) {
        client
            .sql(
                "UPDATE orders SET status = 'cancelled', cancelled_at = DATEADD(HOUR, 1, ordered_at)"
                    + " WHERE order_number = :number")
            .param("number", orderNumbers.get(number))
            .update();
      }
    }
  }

  /** 出荷日の 5 日前に注文したことにする。先の日なら、今注文したことにする。入力は上限いっぱいにする。受注番号を返す。 */
  private String addOrder(String bouquetId, LocalDate shippingDate, OrderChannel channel) {
    OffsetDateTime orderedAt =
        shippingDate.isBefore(today.plusDays(5))
            ? shippingDate.minusDays(5).atTime(now.toOffsetTime())
            : now;
    // すべての文字の欄を上限いっぱいにする（U4 の PD22、SC13、NFR2.13、NFR2.14）
    OrderInput input = FullInputs.order(bouquetId, shippingDate.plusDays(1).toString());
    OrderCheckResult result = ordering.checkOrder(input, orderedAt);
    require(result instanceof OrderCheckResult.Ok);
    OrderCheckResult.Ok checked = (OrderCheckResult.Ok) result;
    PlacementResult placed =
        ordering.placeOrder(
            input, checked.quote(), UUID.randomUUID().toString(), channel, orderedAt);
    require(placed instanceof PlacementResult.Placed);
    return ((PlacementResult.Placed) placed).orderNumber();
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
