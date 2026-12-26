package com.bouquet.demo;

import com.bouquet.accounts.parts.NewStaff;
import com.bouquet.accounts.parts.StaffAdministration;
import com.bouquet.accounts.screen.AccountsScreen;
import com.bouquet.accounts.screen.Credentials;
import com.bouquet.accounts.screen.CustomerRegistration;
import com.bouquet.accounts.screen.LoginTicket;
import com.bouquet.catalog.BouquetSnapshot;
import com.bouquet.catalog.screen.BouquetRegistration;
import com.bouquet.catalog.screen.CatalogScreen;
import com.bouquet.catalog.screen.ItemRegistration;
import com.bouquet.catalog.screen.ItemView;
import com.bouquet.inventory.screen.InventoryScreen;
import com.bouquet.inventory.screen.StockInput;
import com.bouquet.ordering.screen.OrderEntry;
import com.bouquet.ordering.screen.OrderingScreen;
import com.bouquet.ordering.screen.PhoneOrderEntry;
import com.bouquet.shared.DemoLogin;
import com.bouquet.shared.JapanClock;
import com.bouquet.shared.Result;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * デモ起動のとき、架空のスタッフ、商品、在庫、入荷予定、受注を作り直します。
 *
 * <p>表には直接書かず、各まとまりの画面用の入口を通して作ります。受注の日付は、起動した日から数えます。
 */
@Component
@Profile("demo")
public class DemoData implements ApplicationRunner {

  private static final String STAFF_NAME = "デモ担当（架空）";
  private static final String PHONE = "000-0000-0001";
  private static final String ADDRESS = "東京都例区例町 1-2-3";

  private final JdbcTemplate jdbc;
  private final JapanClock clock;
  private final DemoLogin login;
  private final StaffAdministration staffAdministration;
  private final AccountsScreen accounts;
  private final CatalogScreen catalog;
  private final InventoryScreen inventory;
  private final OrderingScreen ordering;

  DemoData(
      JdbcTemplate jdbc,
      JapanClock clock,
      DemoLogin login,
      StaffAdministration staffAdministration,
      AccountsScreen accounts,
      CatalogScreen catalog,
      InventoryScreen inventory,
      OrderingScreen ordering) {
    this.jdbc = jdbc;
    this.clock = clock;
    this.login = login;
    this.staffAdministration = staffAdministration;
    this.accounts = accounts;
    this.catalog = catalog;
    this.inventory = inventory;
    this.ordering = ordering;
  }

  @Override
  public void run(ApplicationArguments args) {
    empty();
    LocalDate today = JapanClock.dateOf(clock.now());
    SessionToken token = registerStaffAndLogin();
    registerCustomer();
    Map<String, ItemView> items = registerItems(token);
    stock(token, items, today);
    List<BouquetSnapshot> bouquets = registerBouquets(token, items);
    placeOrders(token, bouquets, today);
  }

  /** 前の起動で作ったデータを、すべて消します。 */
  private void empty() {
    List<String> tables =
        jdbc.queryForList(
            """
            select format('%I.%I', table_schema, table_name) from information_schema.tables
            where table_schema in ('accounts', 'catalog', 'ordering', 'inventory')
            """,
            String.class);
    jdbc.execute("truncate " + String.join(", ", tables) + " restart identity cascade");
    jdbc.execute("alter sequence ordering.order_number_seq restart");
  }

  private SessionToken registerStaffAndLogin() {
    only(
        staffAdministration.add(
            new NewStaff(
                STAFF_NAME,
                login.email(),
                EnumSet.allOf(Role.class),
                login.password().toCharArray())));
    LoginTicket ticket =
        only(
            accounts.loginStaff(
                SessionToken.NONE, new Credentials(login.email(), login.password())));
    return ticket.token();
  }

  /** 架空の得意先を登録します。登録で入ったログインは、すぐ切ります。 */
  private void registerCustomer() {
    LoginTicket ticket =
        only(
            accounts.registerCustomer(
                SessionToken.NONE,
                new CustomerRegistration(
                    "例 一郎", login.customerEmail(), PHONE, login.customerPassword())));
    only(accounts.logout(ticket.token()));
  }

  private Map<String, ItemView> registerItems(SessionToken token) {
    return List.of(
            new ItemRegistration("赤バラ", "7", "10", "2", "花園フラワーマーケット"),
            new ItemRegistration("ピンクバラ", "7", "10", "2", "花園フラワーマーケット"),
            new ItemRegistration("カーネーション", "10", "10", "2", "グリーンファーム南房総"),
            new ItemRegistration("白ユリ", "6", "5", "3", "グリーンファーム南房総"),
            new ItemRegistration("カスミソウ", "8", "10", "2", "花園フラワーマーケット"),
            new ItemRegistration("ガーベラ", "9", "10", "2", "グリーンファーム南房総"))
        .stream()
        .map(item -> only(catalog.registerItem(token, item)))
        .collect(Collectors.toMap(ItemView::name, item -> item));
  }

  private void stock(SessionToken token, Map<String, ItemView> items, LocalDate today) {
    items.values().forEach(item -> save(token, item, today));
  }

  private void save(SessionToken token, ItemView item, LocalDate today) {
    int arrivalDays = 2 + (int) (item.itemId() % 3);
    StockInput input =
        new StockInput(
            "0",
            today.toString(),
            List.of(
                new StockInput.Lot(today.minusDays(1).toString(), "60"),
                new StockInput.Lot(today.minusDays(2).toString(), "20")),
            List.of(
                new StockInput.Arrival("", today.plusDays(arrivalDays).toString(), "50", false)));
    only(inventory.save(token, String.valueOf(item.itemId()), input));
  }

  private List<BouquetSnapshot> registerBouquets(SessionToken token, Map<String, ItemView> items) {
    return List.of(
            bouquet(items, "記念日の赤バラ花束", "5500", "赤バラ", "10", "カスミソウ", "3"),
            bouquet(items, "やさしいピンクブーケ", "4800", "ピンクバラ", "8", "カスミソウ", "3"),
            bouquet(items, "母の日のカーネーション", "3800", "カーネーション", "10", "カスミソウ", "2"),
            bouquet(items, "白ユリの贈答花束", "6800", "白ユリ", "5", "カスミソウ", "3"),
            bouquet(items, "ガーベラのお祝い花束", "4200", "ガーベラ", "8", "カスミソウ", "3"))
        .stream()
        .map(registration -> only(catalog.registerBouquet(token, registration)))
        .toList();
  }

  private static BouquetRegistration bouquet(
      Map<String, ItemView> items,
      String name,
      String price,
      String firstItem,
      String firstQuantity,
      String secondItem,
      String secondQuantity) {
    return new BouquetRegistration(
        name,
        price,
        "ON_SALE",
        List.of(
            new BouquetRegistration.Line(id(items, firstItem), firstQuantity),
            new BouquetRegistration.Line(id(items, secondItem), secondQuantity)));
  }

  private static String id(Map<String, ItemView> items, String name) {
    return String.valueOf(items.get(name).itemId());
  }

  private void placeOrders(SessionToken token, List<BouquetSnapshot> bouquets, LocalDate today) {
    String[] recipients = {"例 花子", "例 次郎", "例 三郎", "例 四季", "例 五月"};
    for (int i = 0; i < recipients.length; i++) {
      BouquetSnapshot bouquet = bouquets.get(i % bouquets.size());
      // 花材がそろう日（最長のリードタイム 3 日）の翌日より後の、近い日から並べる
      LocalDate delivery = today.plusDays(10L + i * 3L);
      String key = only(ordering.issuePhoneSubmissionKey(token)).value();
      OrderEntry order =
          new OrderEntry(
              String.valueOf(bouquet.bouquetId()),
              delivery.toString(),
              recipients[i],
              ADDRESS,
              PHONE,
              "おめでとうございます");
      only(ordering.placePhoneOrder(token, key, new PhoneOrderEntry("例 一郎", PHONE, order)));
    }
  }

  /** 成功の値を取り出します。断りと故障は、デモの準備ができないので、起動を止めます。 */
  private static <T> T only(Result<T> result) {
    if (result instanceof Result.Ok<T>(T value)) {
      return value;
    }
    throw new IllegalStateException(
        "デモのデータを作れませんでした：" + result.getClass().getSimpleName() + describe(result));
  }

  private static String describe(Result<?> result) {
    return result instanceof Result.Refused<?> refused
        ? "（"
            + refused.reason()
            + "、"
            + refused.errors().stream().map(e -> e.field() + ":" + e.reason()).toList()
            + "）"
        : "";
  }
}
