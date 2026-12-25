package com.bouquet;

import static com.bouquet.PermissionTableTest.Person.CUSTOMER;
import static com.bouquet.PermissionTableTest.Person.EXPIRED;
import static com.bouquet.PermissionTableTest.Person.FLORIST;
import static com.bouquet.PermissionTableTest.Person.NOBODY;
import static com.bouquet.PermissionTableTest.Person.ORDER_CLERK;
import static com.bouquet.PermissionTableTest.Person.PURCHASER;
import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.accounts.screen.AccountsScreen;
import com.bouquet.accounts.screen.Credentials;
import com.bouquet.accounts.screen.CustomerRegistration;
import com.bouquet.accounts.screen.SessionScreen;
import com.bouquet.catalog.screen.BouquetRegistration;
import com.bouquet.catalog.screen.CatalogScreen;
import com.bouquet.catalog.screen.ItemRegistration;
import com.bouquet.inventory.screen.InventoryScreen;
import com.bouquet.inventory.screen.StockInput;
import com.bouquet.ordering.screen.OrderEntry;
import com.bouquet.ordering.screen.OrderListFilter;
import com.bouquet.ordering.screen.OrderNumber;
import com.bouquet.ordering.screen.OrderingScreen;
import com.bouquet.ordering.screen.PhoneOrderEntry;
import com.bouquet.projection.screen.ProjectionScreen;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.HttpBrowser;
import com.bouquet.testing.HttpBrowser.Page;
import com.bouquet.testing.TestAccounts;
import com.bouquet.testing.TestClock;
import com.bouquet.testing.TestShop;
import com.bouquet.web.AllowedAddresses;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * 許可の表（rules.md）と、プログラムの入口、アドレス、使ってよいアドレスの一覧が合うことを確かめます（NFR5.1〜NFR5.4）。
 *
 * <p>入口かアドレスを足したのに、この表に足さなければ失敗します。
 */
@Tag("u1")
class PermissionTableTest extends DatabaseTest {

  /** 呼ぶ人の種類です。EXPIRED は期限が切れた全役割のスタッフ、INACTIVE は停止された全役割のスタッフです（NFR5.9）。 */
  enum Person {
    NOBODY,
    EXPIRED,
    INACTIVE,
    CUSTOMER,
    FLORIST,
    PURCHASER,
    ORDER_CLERK
  }

  private static final Set<Person> ANYONE = EnumSet.allOf(Person.class);
  private static final Set<Person> STAFF = EnumSet.of(FLORIST, PURCHASER, ORDER_CLERK);
  private static final Set<Person> LOGGED_IN =
      EnumSet.of(CUSTOMER, FLORIST, PURCHASER, ORDER_CLERK);
  private static final Set<RefusalReason> PERMISSION_REASONS =
      EnumSet.of(
          RefusalReason.NOT_LOGGED_IN,
          RefusalReason.SESSION_EXPIRED,
          RefusalReason.STAFF_ONLY,
          RefusalReason.CUSTOMER_ONLY,
          RefusalReason.ROLE_MISSING);

  /** 操作 1 つ。 */
  private record Operation(
      Set<Person> allowed, boolean staffOnly, Function<SessionToken, Result<?>> call) {}

  /** 画面のアドレス 1 つ。values は、送る内容か、アドレスの後ろに付ける値。 */
  private record Address(Set<Person> allowed, String example, String... values) {}

  @Autowired private AccountsScreen accounts;
  @Autowired private SessionScreen sessions;
  @Autowired private CatalogScreen catalog;
  @Autowired private OrderingScreen ordering;
  @Autowired private InventoryScreen inventory;
  @Autowired private ProjectionScreen projection;
  @Autowired private TestAccounts testAccounts;
  @Autowired private TestShop shop;
  @Autowired private List<AllowedAddresses> allowedAddresses;
  @Autowired private List<RequestMappingHandlerMapping> mappings;

  private long bouquetId;

  @BeforeEach
  void 花束を用意する() {
    bouquetId = shop.bouquet("記念日のバラ", 5000);
  }

  /** 許可の表です。1 行が、画面用の入口の操作 1 つです。 */
  private Map<String, Operation> operations() {
    Map<String, Operation> all = new TreeMap<>(accountsOperations());
    all.putAll(catalogOperations());
    all.putAll(orderingOperations());
    all.putAll(inventoryOperations());
    all.put(
        "ProjectionScreen.open",
        new Operation(
            EnumSet.of(PURCHASER, ORDER_CLERK), true, token -> projection.open(token, "999")));
    return all;
  }

  private Map<String, Operation> inventoryOperations() {
    StockInput input = new StockInput("0", "2026-12-21", List.of(), List.of());
    return Map.ofEntries(
        Map.entry(
            "InventoryScreen.counts",
            new Operation(EnumSet.of(PURCHASER), true, inventory::counts)),
        Map.entry(
            "InventoryScreen.stockForm",
            new Operation(EnumSet.of(PURCHASER), true, token -> inventory.stockForm(token, "999"))),
        Map.entry(
            "InventoryScreen.save",
            new Operation(
                EnumSet.of(PURCHASER), true, token -> inventory.save(token, "999", input))),
        Map.entry(
            "InventoryScreen.usableUntil",
            new Operation(
                EnumSet.of(PURCHASER),
                true,
                token -> inventory.usableUntil(token, "999", "2026-12-18"))));
  }

  private Map<String, Operation> accountsOperations() {
    return Map.ofEntries(
        Map.entry(
            "AccountsScreen.registerCustomer",
            new Operation(
                ANYONE,
                false,
                token ->
                    accounts.registerCustomer(token, new CustomerRegistration("", "", "", "")))),
        Map.entry(
            "AccountsScreen.loginCustomer",
            new Operation(
                ANYONE, false, token -> accounts.loginCustomer(token, new Credentials("", "")))),
        Map.entry(
            "AccountsScreen.loginStaff",
            new Operation(
                ANYONE, false, token -> accounts.loginStaff(token, new Credentials("", "")))),
        Map.entry(
            "AccountsScreen.currentOperator",
            new Operation(LOGGED_IN, false, accounts::currentOperator)),
        // ほかの操作も続けて確かめるので、今のログインは消さない
        Map.entry(
            "AccountsScreen.logout",
            new Operation(ANYONE, false, _ -> accounts.logout(SessionToken.NONE))),
        Map.entry(
            "SessionScreen.readExpiry", new Operation(LOGGED_IN, false, sessions::readExpiry)),
        Map.entry("SessionScreen.extend", new Operation(LOGGED_IN, false, sessions::extend)),
        Map.entry(
            "SessionScreen.screenOpened", new Operation(LOGGED_IN, false, sessions::screenOpened)));
  }

  private Map<String, Operation> catalogOperations() {
    return Map.ofEntries(
        Map.entry(
            "CatalogScreen.onSaleBouquets",
            new Operation(ANYONE, false, token -> catalog.onSaleBouquets())),
        Map.entry("CatalogScreen.items", new Operation(STAFF, true, catalog::items)),
        Map.entry(
            "CatalogScreen.registerItem",
            new Operation(
                EnumSet.of(PURCHASER),
                true,
                token ->
                    catalog.registerItem(token, new ItemRegistration("赤バラ", "5", "1", "1", "A")))),
        Map.entry(
            "CatalogScreen.itemToChange",
            new Operation(
                EnumSet.of(PURCHASER), true, token -> catalog.itemToChange(token, "999"))),
        Map.entry(
            "CatalogScreen.changeItem",
            new Operation(
                EnumSet.of(PURCHASER),
                true,
                token ->
                    catalog.changeItem(
                        token, "999", "1", new ItemRegistration("赤バラ", "5", "1", "1", "A")))),
        Map.entry(
            "CatalogScreen.bouquets", new Operation(EnumSet.of(FLORIST), true, catalog::bouquets)),
        Map.entry(
            "CatalogScreen.bouquetToChange",
            new Operation(
                EnumSet.of(FLORIST), true, token -> catalog.bouquetToChange(token, "999"))),
        Map.entry(
            "CatalogScreen.registerBouquet",
            new Operation(
                EnumSet.of(FLORIST),
                true,
                token -> catalog.registerBouquet(token, emptyBouquet()))),
        Map.entry(
            "CatalogScreen.changeBouquet",
            new Operation(
                EnumSet.of(FLORIST),
                true,
                token -> catalog.changeBouquet(token, "999", "1", emptyBouquet()))),
        Map.entry(
            "CatalogScreen.changeSaleStatus",
            new Operation(
                EnumSet.of(FLORIST),
                true,
                token -> catalog.changeSaleStatus(token, "999", "STOPPED"))));
  }

  private static BouquetRegistration emptyBouquet() {
    return new BouquetRegistration("名前", "1", "ON_SALE", List.of());
  }

  private Map<String, Operation> orderingOperations() {
    OrderEntry entry =
        new OrderEntry(String.valueOf(bouquetId), "2026-12-25", "例 花子", "例町 1", "000", null);
    return Map.ofEntries(
        Map.entry(
            "OrderingScreen.checkInput",
            new Operation(EnumSet.of(CUSTOMER), false, token -> ordering.checkInput(token, entry))),
        Map.entry(
            "OrderingScreen.issueSubmissionKey",
            new Operation(EnumSet.of(CUSTOMER), false, ordering::issueSubmissionKey)),
        Map.entry(
            "OrderingScreen.placeWebOrder",
            new Operation(
                EnumSet.of(CUSTOMER),
                false,
                token -> ordering.placeWebOrder(token, "でたらめ", entry))),
        Map.entry(
            "OrderingScreen.issuePhoneSubmissionKey",
            new Operation(EnumSet.of(ORDER_CLERK), true, ordering::issuePhoneSubmissionKey)),
        Map.entry(
            "OrderingScreen.placePhoneOrder",
            new Operation(
                EnumSet.of(ORDER_CLERK),
                true,
                token ->
                    ordering.placePhoneOrder(
                        token, "でたらめ", new PhoneOrderEntry("例 電話子", "000", entry)))),
        Map.entry(
            "OrderingScreen.ownOrder",
            new Operation(
                EnumSet.of(CUSTOMER),
                false,
                token -> ordering.ownOrder(token, new OrderNumber(999)))),
        Map.entry(
            "OrderingScreen.deliveryWindow",
            new Operation(
                EnumSet.of(CUSTOMER), false, token -> ordering.deliveryWindow(token, bouquetId))),
        Map.entry(
            "OrderingScreen.orders",
            new Operation(
                EnumSet.of(ORDER_CLERK),
                true,
                token -> ordering.orders(token, OrderListFilter.none()))),
        Map.entry(
            "OrderingScreen.orderDetail",
            new Operation(
                EnumSet.of(ORDER_CLERK),
                true,
                token -> ordering.orderDetail(token, new OrderNumber(999)))),
        Map.entry(
            "OrderingScreen.cancelOrder",
            new Operation(
                EnumSet.of(ORDER_CLERK),
                true,
                token -> ordering.cancelOrder(token, new OrderNumber(999)))));
  }

  /** 画面のアドレスの表です。 */
  private Map<String, Address> addresses() {
    String id = String.valueOf(bouquetId);
    String[] entry = TestShop.orderEntry(bouquetId);
    Map<String, Address> all =
        new HashMap<>(
            Map.ofEntries(
                Map.entry("GET /", new Address(ANYONE, "/")),
                Map.entry("GET /login", new Address(ANYONE, "/login")),
                Map.entry(
                    "POST /login", new Address(ANYONE, "/login", "email", "", "password", "")),
                Map.entry("GET /register", new Address(ANYONE, "/register")),
                Map.entry("POST /register", new Address(ANYONE, "/register", "email", "")),
                Map.entry(
                    "GET /orders/new",
                    new Address(EnumSet.of(CUSTOMER), "/orders/new?bouquetId=" + id)),
                Map.entry(
                    "GET /orders/confirm",
                    new Address(ANYONE, "/orders/confirm?bouquetId=" + id)), // S-02a へ移すだけ
                Map.entry(
                    "POST /orders/confirm",
                    new Address(EnumSet.of(CUSTOMER), "/orders/confirm?bouquetId=" + id, entry)),
                Map.entry("POST /orders", new Address(EnumSet.of(CUSTOMER), "/orders", entry)),
                Map.entry(
                    "GET /orders/{orderNumber}",
                    new Address(EnumSet.of(CUSTOMER), "/orders/00999")),
                Map.entry("GET /staff/login", new Address(ANYONE, "/staff/login")),
                Map.entry(
                    "POST /staff/login",
                    new Address(ANYONE, "/staff/login", "email", "", "password", "")),
                Map.entry(
                    "GET /staff/orders", new Address(EnumSet.of(ORDER_CLERK), "/staff/orders")),
                Map.entry(
                    "GET /staff/orders/phone",
                    new Address(EnumSet.of(ORDER_CLERK), "/staff/orders/phone")),
                Map.entry(
                    "POST /staff/orders/phone",
                    new Address(
                        EnumSet.of(ORDER_CLERK), "/staff/orders/phone", "submissionKey", "でたらめ")),
                Map.entry(
                    "GET /staff/orders/{orderNumber}",
                    new Address(EnumSet.of(ORDER_CLERK), "/staff/orders/00999")),
                Map.entry(
                    "GET /staff/orders/{orderNumber}/cancel",
                    new Address(EnumSet.of(ORDER_CLERK), "/staff/orders/999/cancel")),
                Map.entry(
                    "POST /staff/orders/{orderNumber}/cancel",
                    new Address(EnumSet.of(ORDER_CLERK), "/staff/orders/999/cancel")),
                Map.entry("GET /session", new Address(LOGGED_IN, "/session")),
                Map.entry("POST /session/extend", new Address(LOGGED_IN, "/session/extend")),
                Map.entry("POST /logout", new Address(ANYONE, "/logout")),
                Map.entry("POST /staff/logout", new Address(ANYONE, "/staff/logout"))));
    all.putAll(productAddresses(id));
    all.putAll(inventoryAddresses());
    all.put(
        "GET /staff/projection",
        new Address(EnumSet.of(PURCHASER, ORDER_CLERK), "/staff/projection"));
    return all;
  }

  /** 在庫と入荷予定の画面のアドレスです。 */
  private static Map<String, Address> inventoryAddresses() {
    return Map.ofEntries(
        Map.entry("GET /staff/inventory", new Address(EnumSet.of(PURCHASER), "/staff/inventory")),
        Map.entry(
            "GET /staff/inventory/{itemId}",
            new Address(EnumSet.of(PURCHASER), "/staff/inventory/1")),
        Map.entry(
            "POST /staff/inventory/{itemId}",
            new Address(EnumSet.of(PURCHASER), "/staff/inventory/1", "version", "0")),
        Map.entry(
            "GET /staff/inventory/{itemId}/usable-until",
            new Address(
                EnumSet.of(PURCHASER), "/staff/inventory/1/usable-until?arrivedOn=2026-12-18")),
        Map.entry(
            "POST /staff/inventory/{itemId}/latest",
            new Address(EnumSet.of(PURCHASER), "/staff/inventory/1/latest", "version", "0")),
        Map.entry(
            "POST /staff/inventory/{itemId}/rows",
            new Address(EnumSet.of(PURCHASER), "/staff/inventory/1/rows", "change", "add-lot")));
  }

  /** 商品の管理の画面のアドレスです。 */
  private static Map<String, Address> productAddresses(String id) {
    return Map.ofEntries(
        Map.entry("GET /staff/items", new Address(EnumSet.of(PURCHASER), "/staff/items")),
        Map.entry("GET /staff/items/new", new Address(EnumSet.of(PURCHASER), "/staff/items/new")),
        Map.entry(
            "POST /staff/items", new Address(EnumSet.of(PURCHASER), "/staff/items", "name", "")),
        Map.entry(
            "GET /staff/items/{itemId}/edit",
            new Address(EnumSet.of(PURCHASER), "/staff/items/1/edit")),
        Map.entry(
            "POST /staff/items/{itemId}",
            new Address(EnumSet.of(PURCHASER), "/staff/items/1", "name", "", "revision", "1")),
        Map.entry("GET /staff/bouquets", new Address(EnumSet.of(FLORIST), "/staff/bouquets")),
        Map.entry(
            "GET /staff/bouquets/{bouquetId}/edit",
            new Address(EnumSet.of(FLORIST), "/staff/bouquets/" + id + "/edit")),
        Map.entry(
            "POST /staff/bouquets/{bouquetId}",
            new Address(EnumSet.of(FLORIST), "/staff/bouquets/" + id, "name", "", "revision", "1")),
        Map.entry(
            "POST /staff/bouquets/{bouquetId}/rows",
            new Address(EnumSet.of(FLORIST), "/staff/bouquets/" + id + "/rows", "change", "add")),
        Map.entry(
            "POST /staff/bouquets/{bouquetId}/sale-status",
            new Address(
                EnumSet.of(FLORIST),
                "/staff/bouquets/" + id + "/sale-status",
                "saleStatus",
                "ON_SALE")),
        Map.entry(
            "GET /staff/bouquets/new", new Address(EnumSet.of(FLORIST), "/staff/bouquets/new")),
        Map.entry(
            "POST /staff/bouquets",
            new Address(EnumSet.of(FLORIST), "/staff/bouquets", "name", "")),
        Map.entry(
            "POST /staff/bouquets/rows",
            new Address(EnumSet.of(FLORIST), "/staff/bouquets/rows", "change", "add")));
  }

  /** 業務の部品を通らない例外です（security-design.md）。 */
  private static final Set<String> EXCEPTIONS = Set.of("GET /error", "GET /health");

  private static final String STATIC_FILES = "GET /assets/**";

  @Test
  void 画面用の入口の操作と_許可の表に過不足がない() {
    Set<String> actual =
        Stream.of(
                AccountsScreen.class,
                SessionScreen.class,
                CatalogScreen.class,
                OrderingScreen.class,
                InventoryScreen.class,
                ProjectionScreen.class)
            .flatMap(type -> Arrays.stream(type.getDeclaredMethods()))
            .filter(method -> !method.isSynthetic())
            .map(PermissionTableTest::nameOf)
            .collect(Collectors.toCollection(TreeSet::new));

    assertThat(actual).containsExactlyInAnyOrderElementsOf(operations().keySet());
  }

  @Test
  void 登録されたアドレスと_使ってよい一覧と_表に過不足がない() {
    Set<String> expected = new TreeSet<>(addresses().keySet());
    expected.addAll(EXCEPTIONS);
    Set<String> mapped = mappedAddresses();

    // 失敗の画面は、どの送り方で失敗しても使う
    assertThat(mapped).contains("ANY /error");
    mapped.remove("ANY /error");
    mapped.add("GET /error");
    assertThat(mapped).containsExactlyInAnyOrderElementsOf(expected);

    expected.add(STATIC_FILES);
    assertThat(
            allowedAddresses.stream()
                .flatMap(list -> list.addresses().stream())
                .map(address -> address.method() + " " + address.pattern()))
        .containsExactlyInAnyOrderElementsOf(expected);
  }

  @ParameterizedTest
  @EnumSource(Person.class)
  void すべての操作を_許された人だけが使える(Person person) {
    SessionToken token = tokenOf(person);

    operations()
        .forEach((name, operation) -> {
          Result<?> result = operation.call().apply(token);
          if (operation.allowed().contains(person)) {
            assertThat(PERMISSION_REASONS.stream().filter(result::refusedFor)).as(name).isEmpty();
            assertThat(result).as(name).isNotInstanceOf(Result.Failed.class);
          } else {
            assertThat(result)
                .as(name)
                .isEqualTo(Result.refused(reasonFor(person, operation.staffOnly())));
          }
        });
    assertThat(countOf("ordering.customer_order")).isZero();
  }

  @ParameterizedTest
  @EnumSource(Person.class)
  void すべてのアドレスを_許された人だけが使え_ほかの人は決まった行き先へ移る(Person person) {
    SessionToken token = tokenOf(person);

    // ログアウトは、ほかのアドレスを確かめた後に動かす
    addresses().entrySet().stream()
        .sorted(Comparator.comparing(row -> row.getKey().endsWith("/logout")))
        .forEach(row -> {
          String name = row.getKey();
          Address address = row.getValue();
          HttpBrowser browser = new HttpBrowser(port).withSession(token);
          Page page =
              name.startsWith("GET")
                  ? browser.get(address.example())
                  : browser.post(address.example(), address.values());
          if (address.allowed().contains(person)) {
            assertThat(page.status()).as(name).isIn(200, 302, 404, 422);
            // ログインの画面へ移るのは、ログアウトだけ
            assertThat(page.location())
                .as(name)
                .doesNotContain(
                    name.endsWith("/logout")
                        ? new String[] {"login?return", "notice=expired"}
                        : new String[] {"login"});
          } else {
            assertRefused(person, name, address.example(), page);
          }
        });
  }

  private static void assertRefused(Person person, String name, String address, Page page) {
    String outcome = page.status() + " " + page.location();
    if (address.startsWith("/session")) {
      assertThat(outcome + page.body())
          .as(name)
          .isEqualTo(person == EXPIRED ? "401 expired" : "401 none");
    } else if (address.startsWith("/staff") && STAFF.contains(person)) {
      assertThat(outcome).as(name).isEqualTo("403 ");
      assertThat(page.body()).contains("この画面は使えません");
    } else {
      assertThat(outcome)
          .as(name)
          .startsWith("302 " + (address.startsWith("/staff") ? "/staff" : "") + "/login?return=");
      assertThat(page.location().endsWith("&notice=expired")).as(name).isEqualTo(person == EXPIRED);
    }
  }

  private Set<String> mappedAddresses() {
    return mappings.stream()
        .flatMap(mapping -> mapping.getHandlerMethods().keySet().stream())
        .flatMap(info -> {
          Set<String> methods =
              info.getMethodsCondition().getMethods().stream()
                  .map(Enum::name)
                  .collect(Collectors.toSet());
          return info.getPatternValues().stream()
              .flatMap(pattern ->
                  (methods.isEmpty() ? Set.of("ANY") : methods)
                      .stream().map(method -> method + " " + pattern));
        })
        .collect(Collectors.toCollection(TreeSet::new));
  }

  private SessionToken tokenOf(Person person) {
    return switch (person) {
      case NOBODY -> SessionToken.NONE;
      case EXPIRED -> {
        SessionToken token = testAccounts.loggedInStaff(Role.values());
        testClock.set(TestClock.DEFAULT_NOW.plusHours(2));
        yield token;
      }
      case INACTIVE -> {
        SessionToken token = testAccounts.loggedInStaff(Role.values());
        jdbc.update("update accounts.staff_member set active = false");
        yield token;
      }
      case CUSTOMER -> testAccounts.loggedInCustomer();
      case FLORIST -> testAccounts.loggedInStaff(Role.FLORIST);
      case PURCHASER -> testAccounts.loggedInStaff(Role.PURCHASER);
      case ORDER_CLERK -> testAccounts.loggedInStaff(Role.ORDER_CLERK);
    };
  }

  private static RefusalReason reasonFor(Person person, boolean staffOnly) {
    return switch (person) {
      case NOBODY, INACTIVE -> RefusalReason.NOT_LOGGED_IN;
      case EXPIRED -> RefusalReason.SESSION_EXPIRED;
      case CUSTOMER -> RefusalReason.STAFF_ONLY;
      case FLORIST, PURCHASER, ORDER_CLERK ->
          staffOnly ? RefusalReason.ROLE_MISSING : RefusalReason.CUSTOMER_ONLY;
    };
  }

  private static String nameOf(Method method) {
    return method.getDeclaringClass().getSimpleName() + "." + method.getName();
  }
}
