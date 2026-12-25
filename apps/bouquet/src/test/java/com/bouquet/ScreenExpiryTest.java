package com.bouquet;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.HttpBrowser;
import com.bouquet.testing.HttpBrowser.Page;
import com.bouquet.testing.TestAccounts;
import com.bouquet.testing.TestClock;
import com.bouquet.testing.TestShop;
import com.bouquet.web.AllowedAddresses;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 画面を開くたびに期限が延び、期限の知らせに要る値が付くことを、すべてのアドレスで確かめます（BR10.2、BR10.3、NFR1.8）。
 *
 * <p>画面を足したのに、この表に足さなければ失敗します。
 */
@Tag("u2")
class ScreenExpiryTest extends DatabaseTest {

  private static final OffsetDateTime START = TestClock.DEFAULT_NOW;

  /** ログインしていない人の画面と、画面でないもの。開いても延びない。 */
  private static final Set<String> NOT_EXTENDING =
      Set.of(
          "/login",
          "/register",
          "/orders/confirm", // 入力の画面へ移すだけ
          "/staff/login",
          "/session",
          "/health",
          "/error",
          "/assets/**");

  /** 電話注文の画面（S-12）は、開くたびに確定用の番号を発行するので、期限の延長のほかに、古い番号の整理と番号の書き込みが付く（BR38.5）。 */
  private static final String PHONE_ORDER = "/staff/orders/phone";

  private static final int PHONE_ORDER_WRITES = 3;

  private static final Map<String, String> CUSTOMER_SCREENS =
      Map.of(
          "/", "/",
          "/orders/new", "/orders/new?bouquetId=1",
          "/orders/{orderNumber}", "/orders/00001");

  private static final Map<String, String> STAFF_SCREENS =
      Map.ofEntries(
          Map.entry("/staff/orders", "/staff/orders"),
          Map.entry(PHONE_ORDER, PHONE_ORDER),
          Map.entry("/staff/orders/{orderNumber}", "/staff/orders/00001"),
          Map.entry("/staff/orders/{orderNumber}/cancel", "/staff/orders/1/cancel"),
          Map.entry("/staff/items", "/staff/items"),
          Map.entry("/staff/items/new", "/staff/items/new"),
          Map.entry("/staff/items/{itemId}/edit", "/staff/items/1/edit"),
          Map.entry("/staff/bouquets", "/staff/bouquets"),
          Map.entry("/staff/bouquets/{bouquetId}/edit", "/staff/bouquets/1/edit"),
          Map.entry("/staff/bouquets/new", "/staff/bouquets/new"),
          Map.entry("/staff/projection", "/staff/projection"),
          Map.entry("/staff/inventory", "/staff/inventory"),
          Map.entry("/staff/inventory/{itemId}", "/staff/inventory/1"),
          Map.entry(
              "/staff/inventory/{itemId}/usable-until",
              "/staff/inventory/1/usable-until?arrivedOn=2026-12-20"));

  @Autowired private TestAccounts testAccounts;
  @Autowired private TestShop shop;
  @Autowired private List<AllowedAddresses> allowedAddresses;

  @BeforeEach
  void 花束と受注を用意する() {
    shop.bouquet("記念日のバラ", 5000);
    shop.orders(1);
  }

  @Test
  void 画面のアドレスに_表の漏れがない() {
    Set<String> known = new TreeSet<>(NOT_EXTENDING);
    known.addAll(CUSTOMER_SCREENS.keySet());
    known.addAll(STAFF_SCREENS.keySet());

    assertThat(
            allowedAddresses.stream()
                .flatMap(list -> list.addresses().stream())
                .filter(address -> "GET".equals(address.method()))
                .map(AllowedAddresses.Address::pattern)
                .collect(Collectors.toSet()))
        .isEqualTo(known);
  }

  @Test
  void ログインしている画面は_開くと必ず期限が延び_書き込みは_1_回だけである() {
    SessionToken customer = testAccounts.loggedInCustomer();
    assertExtends(customer, CUSTOMER_SCREENS.values(), 200);
    jdbc.update("delete from accounts.login_session");

    SessionToken staff = testAccounts.loggedInStaff(Role.values());
    assertExtends(staff, STAFF_SCREENS.values(), 200);
    jdbc.update("delete from accounts.login_session");

    // 役割が合わないときの S-13
    SessionToken florist = testAccounts.loggedInStaff(Role.FLORIST);
    assertExtends(florist, List.of("/staff/orders"), 403);
  }

  @Test
  void ログインの画面を開いても_期限は延びない() {
    HttpBrowser browser = new HttpBrowser(port).withSession(testAccounts.loggedInCustomer());
    testClock.set(START.plusMinutes(10));

    for (String path : List.of("/login", "/register", "/staff/login", "/session")) {
      assertThat(browser.get(path).status()).isEqualTo(200);
    }

    assertThat(lastActivity()).isEqualTo(START);
  }

  @Test
  void 画面に_残りの秒の数と_2_つの行き先を書く() {
    HttpBrowser customer = new HttpBrowser(port).withSession(testAccounts.loggedInCustomer());
    HttpBrowser staff =
        new HttpBrowser(port).withSession(testAccounts.loggedInStaff(Role.values()));

    assertThat(customer.get("/orders/new?bouquetId=1").body())
        .contains("data-seconds-until-warning=\"6900\"", "data-seconds-until-expiry=\"7200\"")
        .contains(
            "\"/login?return=%2Forders%2Fnew%3FbouquetId%3D1&amp;notice=expired\"",
            "\"/login?return=%2Forders%2Fnew%3FbouquetId%3D1\"")
        .contains("data-testid=\"session-notice\"", "role=\"status\"", "data-testid=\"logout\"");
    assertThat(staff.get("/staff/items/new").body())
        .contains(
            "\"/staff/login?return=%2Fstaff%2Fitems%2Fnew&amp;notice=expired\"",
            "\"/staff/login?return=%2Fstaff%2Fitems%2Fnew\"")
        .contains("data-testid=\"logout\"");
  }

  @Test
  void 入力の誤りで戻った画面でも_期限が延びて_知らせの値が付く() {
    HttpBrowser browser = new HttpBrowser(port).withSession(testAccounts.loggedInCustomer());
    browser.get("/login");
    testClock.set(START.plusMinutes(30));

    Page page = browser.post("/orders/confirm?bouquetId=1", "recipientName", "例 花子");

    assertThat(page.status()).isEqualTo(422);
    assertThat(page.body()).contains("data-seconds-until-expiry=\"7200\"");
    assertThat(lastActivity()).isEqualTo(START.plusMinutes(30));
  }

  private void assertExtends(SessionToken token, Iterable<String> paths, int status) {
    OffsetDateTime now = START;
    for (String path : paths) {
      now = now.plusMinutes(10);
      testClock.set(now);
      List<String> writes =
          queryCounter.writesDuring(() ->
              assertThat(new HttpBrowser(port).withSession(token).get(path).status())
                  .as(path)
                  .isEqualTo(status));
      assertThat(lastActivity()).as(path).isEqualTo(now);
      assertThat(writes).as(path).hasSize(path.equals(PHONE_ORDER) ? PHONE_ORDER_WRITES : 1);
    }
    testClock.set(START);
  }

  private OffsetDateTime lastActivity() {
    return jdbc.queryForObject(
            "select last_activity_at from accounts.login_session", OffsetDateTime.class)
        .withOffsetSameInstant(START.getOffset());
  }
}
