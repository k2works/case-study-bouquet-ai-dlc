package bouquet.demo;

import bouquet.accounts.Accounts;
import bouquet.accounts.CustomerAccounts;
import bouquet.catalog.Catalog;
import bouquet.catalog.ItemInput;
import bouquet.catalog.ProductInput;
import bouquet.catalog.ShopContactInput;
import bouquet.catalog.ShopContacts;
import bouquet.catalog.SupplierInput;
import bouquet.ordering.OrderRequest;
import bouquet.ordering.Ordering;
import bouquet.purchasing.NewPurchase;
import bouquet.purchasing.Purchasing;
import bouquet.shared.Actor;
import bouquet.shared.BusinessCalendar;
import bouquet.shared.Result;
import bouquet.shared.Secret;
import bouquet.stockplanning.InitialStock;
import bouquet.stockplanning.StockPlanning;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.List;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * デモ起動のとき、起動のたびに、架空の担当者、単品、商品、在庫、入荷予定、受注を作り直す。
 *
 * <p>画面を受け付ける前に済ませる。表には直接書かず、各部品の入口を通して作る。消すのは、前の起動で作った分だけである。日付は、起動した日から数える。
 */
@Component
@Profile("demo")
@ConditionalOnWebApplication
class DemoData implements SmartInitializingSingleton {
  private static final Logger LOG = LoggerFactory.getLogger(DemoData.class);

  /** 消さない表。表の変更の履歴と、表を作る変更が 1 行だけ入れる表。 */
  private static final List<String> KEPT_TABLES =
      List.of("flyway_schema_history", "health_probe", "service_state", "purchase_number_counter");

  private static final String STAFF_NAME = "デモ担当（架空）";
  private static final String CUSTOMER_EMAIL = "demo-customer@example.com";
  private static final String PHONE = "000-0000-0000";
  private static final String ADDRESS = "東京都例区例町 1-2-3";
  private static final int ORDER_DATE_TRIES = 8;

  private record SupplierSeed(String name, String contact) {}

  private record ItemSeed(
      String code, String name, int supplier, int shelfLife, int leadTime, int unit) {}

  private record ProductSeed(
      String code,
      String name,
      int price,
      String firstItem,
      int firstQuantity,
      String secondItem,
      int secondQuantity) {}

  private static final List<SupplierSeed> SUPPLIERS =
      List.of(
          new SupplierSeed("花園フラワーマーケット（架空）", "03-0000-0001"),
          new SupplierSeed("グリーンファーム南房総（架空）", "03-0000-0002"));

  private static final List<ItemSeed> ITEMS =
      List.of(
          new ItemSeed("ROSE-RED", "赤バラ", 0, 7, 2, 10),
          new ItemSeed("ROSE-PINK", "ピンクバラ", 0, 7, 2, 10),
          new ItemSeed("BABYS-BREATH", "カスミソウ", 0, 8, 2, 10),
          new ItemSeed("CARNATION", "カーネーション", 1, 10, 2, 10),
          new ItemSeed("LILY-WHITE", "白ユリ", 1, 6, 3, 5),
          new ItemSeed("GERBERA", "ガーベラ", 1, 9, 2, 10));

  private static final List<ProductSeed> PRODUCTS =
      List.of(
          new ProductSeed("ANNIVERSARY-RED", "記念日の赤バラ花束", 5500, "ROSE-RED", 10, "BABYS-BREATH", 3),
          new ProductSeed("GENTLE-PINK", "やさしいピンクブーケ", 4800, "ROSE-PINK", 8, "BABYS-BREATH", 3),
          new ProductSeed("MOTHERS-DAY", "母の日のカーネーション", 3800, "CARNATION", 10, "BABYS-BREATH", 2),
          new ProductSeed("LILY-GIFT", "白ユリの贈答花束", 6800, "LILY-WHITE", 5, "BABYS-BREATH", 3),
          new ProductSeed(
              "GERBERA-CELEBRATE", "ガーベラのお祝い花束", 4200, "GERBERA", 8, "BABYS-BREATH", 3));

  private static final List<String> RECIPIENTS = List.of("例 花子", "例 次郎", "例 三郎", "例 四季", "例 五月");

  private final JdbcTemplate jdbc;
  private final BusinessCalendar calendar;
  private final DemoLogin login;
  private final Accounts accounts;
  private final CustomerAccounts customers;
  private final Catalog catalog;
  private final ShopContacts shopContacts;
  private final StockPlanning planning;
  private final Purchasing purchasing;
  private final Ordering ordering;

  DemoData(
      JdbcTemplate jdbc,
      BusinessCalendar calendar,
      DemoLogin login,
      Accounts accounts,
      CustomerAccounts customers,
      Catalog catalog,
      ShopContacts shopContacts,
      StockPlanning planning,
      Purchasing purchasing,
      Ordering ordering) {
    this.jdbc = jdbc;
    this.calendar = calendar;
    this.login = login;
    this.accounts = accounts;
    this.customers = customers;
    this.catalog = catalog;
    this.shopContacts = shopContacts;
    this.planning = planning;
    this.purchasing = purchasing;
    this.ordering = ordering;
  }

  @Override
  public void afterSingletonsInstantiated() {
    empty();
    var today = calendar.today();
    var staff = Actor.staff(DemoLogin.STAFF_ID, true);
    registerStaff(staff);
    only(shopContacts.save(staff, null, new ShopContactInput("000-0000-0000", "9:00〜18:00（架空）")));
    var suppliers = registerSuppliers(staff);
    registerItems(staff, suppliers);
    registerProducts(staff);
    stock(staff, today);
    var orders = placeOrders(today);
    LOG.atInfo()
        .addKeyValue("event", "demo.prepared")
        .addKeyValue("items", ITEMS.size())
        .addKeyValue("products", PRODUCTS.size())
        .addKeyValue("orders", orders)
        .log("デモの架空のデータを作りました。");
  }

  /** 前の起動で作ったデータを、すべて消す。 */
  private void empty() {
    var tables =
        jdbc
            .queryForList(
                "SELECT format('%I', tablename) FROM pg_tables WHERE schemaname = current_schema()",
                String.class)
            .stream()
            .filter(name -> !KEPT_TABLES.contains(name))
            .collect(Collectors.joining(", "));
    jdbc.execute("TRUNCATE " + tables + " RESTART IDENTITY CASCADE");
    jdbc.execute("UPDATE purchase_number_counter SET last_number = 0");
    jdbc.execute("ALTER SEQUENCE order_number_seq RESTART WITH 1");
    jdbc.execute(
        "UPDATE service_state SET is_suspended = false, reason = NULL, changed_at = now()");
  }

  /** 最初の管理者を作り、パスワードを今回の値に決める（仮のパスワードのままにしない）。 */
  private void registerStaff(Actor staff) {
    only(accounts.createFirstAdmin(Actor.system("demo"), DemoLogin.STAFF_ID, STAFF_NAME));
    only(accounts.changePassword(staff, new Secret(login.password())));
  }

  private List<String> registerSuppliers(Actor staff) {
    return SUPPLIERS.stream()
        .map(seed -> {
          var id = catalog.newSupplierId();
          only(catalog.registerSupplier(staff, id, new SupplierInput(seed.name(), seed.contact())));
          return id;
        })
        .toList();
  }

  private void registerItems(Actor staff, List<String> suppliers) {
    for (var seed : ITEMS) {
      only(
          catalog.registerItem(
              staff,
              seed.code(),
              new ItemInput(
                  seed.name(),
                  suppliers.get(seed.supplier()),
                  seed.shelfLife(),
                  seed.leadTime(),
                  seed.unit())));
    }
  }

  private void registerProducts(Actor staff) {
    for (var seed : PRODUCTS) {
      var recipe =
          List.of(
              new ProductInput.Line(seed.firstItem(), seed.firstQuantity()),
              new ProductInput.Line(seed.secondItem(), seed.secondQuantity()));
      only(
          catalog.registerProduct(
              staff, seed.code(), new ProductInput(seed.name(), "架空の商品です。", seed.price(), recipe)));
    }
  }

  /** 前日と前々日に入荷した分と、これから入荷する予定を入れる。 */
  private void stock(Actor staff, LocalDate today) {
    for (var item : ITEMS) {
      only(
          planning.registerInitialStock(
              staff, new InitialStock(item.code(), today.minusDays(1), 60, key())));
      only(
          planning.registerInitialStock(
              staff, new InitialStock(item.code(), today.minusDays(2), 20, key())));
      only(
          purchasing.record(
              staff,
              new NewPurchase(item.code(), 50, 50, today.plusDays(item.leadTime() + 1L), key())));
    }
  }

  /** 架空の得意先が、数件の注文を確定する。日付は、受けられる日を近い順に試す。受けられなくても、起動は止めない。 */
  private int placeOrders(LocalDate today) {
    var grant =
        only(customers.register("例 一郎", CUSTOMER_EMAIL, new Secret(login.customerPassword())));
    var customer = only(customers.identifyCustomer(grant.sessionToken())).actor();
    var placed = 0;
    for (var i = 0; i < RECIPIENTS.size(); i++) {
      var product = PRODUCTS.get(i % PRODUCTS.size());
      var first = today.plusDays(4L + i * 2L);
      for (var offset = 0; offset < ORDER_DATE_TRIES; offset++) {
        var request =
            new OrderRequest(
                key(),
                product.code(),
                first.plusDays(offset),
                RECIPIENTS.get(i),
                ADDRESS,
                PHONE,
                "例 一郎",
                "おめでとうございます");
        if (ordering.confirmOrder(customer, request).isDone()) {
          placed++;
          break;
        }
      }
    }
    customers.logOut(grant.sessionToken());
    return placed;
  }

  /** 送信ごとの番号。128 ビットの乱数の 16 進数 32 桁。 */
  private static String key() {
    var bytes = new byte[16];
    new SecureRandom().nextBytes(bytes);
    return HexFormat.of().formatHex(bytes);
  }

  /** できた値を取り出す。断られたら、デモを用意できないので、起動を止める。 */
  private static <T> T only(Result<T> result) {
    if (result.isDone()) {
      return result.value();
    }
    var refusal = result.refusal();
    var details =
        refusal.fieldErrors().stream()
            .map(error -> error.field() + ":" + error.message())
            .collect(Collectors.joining("、"));
    throw new IllegalStateException(
        "デモのデータを作れませんでした: " + refusal.reason() + (details.isEmpty() ? "" : "（" + details + "）"));
  }
}
