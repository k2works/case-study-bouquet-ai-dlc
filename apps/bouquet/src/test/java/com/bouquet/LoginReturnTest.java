package com.bouquet;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.accounts.screen.Credentials;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.HttpBrowser;
import com.bouquet.testing.HttpBrowser.Page;
import com.bouquet.testing.TestAccounts;
import com.bouquet.testing.TestClock;
import com.bouquet.testing.TestShop;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

/** ログインの画面へ進むときの知らせと、ログインの後の戻り先を、HTTP で確かめます（BR9.1、BR10.1、BR10.6、NFR5.11）。 */
@Tag("u2")
class LoginReturnTest extends DatabaseTest {

  private static final String EXPIRED = "時間がたったため、もう一度ログインしてください。";

  @Autowired private TestAccounts testAccounts;
  @Autowired private TestShop shop;

  private long bouquetId;

  @BeforeEach
  void 花束を用意する() {
    bouquetId = shop.bouquet("記念日のバラ", 5000);
  }

  @ParameterizedTest
  @CsvSource({"/orders/new?bouquetId=1, /orders/new?bouquetId=1", "/orders/00012, /orders/00012"})
  void 期限が切れた得意先は_知らせを見てログインし_開こうとした画面へ戻る(String opened, String expected) {
    HttpBrowser browser = new HttpBrowser(port).withSession(testAccounts.loggedInCustomer());
    testClock.set(TestClock.DEFAULT_NOW.plusHours(2));

    Page moved = browser.get(opened);

    assertThat(moved.location())
        .isEqualTo("/login?return=" + encoded(expected) + "&notice=expired");
    Page form = browser.get(moved.location());
    assertThat(form.body()).contains(EXPIRED);
    assertThat(form.field("return")).isEqualTo(expected);
    assertThat(
            login(browser, "/login", testAccounts.customer("例 次郎", "jiro@example.com"), expected))
        .isEqualTo(expected);
  }

  @Test
  void 送信の途中で切れたら_入力の画面へ戻り_入力は残さない() {
    HttpBrowser browser = new HttpBrowser(port).withSession(testAccounts.loggedInCustomer());
    browser.get("/login");
    testClock.set(TestClock.DEFAULT_NOW.plusHours(2));
    String order = encoded("/orders/new?bouquetId=" + bouquetId);

    for (String path : new String[] {"/orders/confirm?bouquetId=" + bouquetId, "/orders"}) {
      assertThat(browser.post(path, TestShop.orderEntry(bouquetId)).location())
          .isEqualTo("/login?return=" + order + "&notice=expired");
    }
    assertThat(countOf("ordering.customer_order")).isZero();
  }

  @ParameterizedTest
  @CsvSource({
    "/staff/orders, /staff/orders",
    "/staff/items?registered=1, /staff/items",
    "/staff/items/new, /staff/items/new",
    "/staff/items/12/edit, /staff/items/12/edit",
    "/staff/bouquets?stopped=1, /staff/bouquets",
    "/staff/bouquets/12/edit, /staff/bouquets/12/edit",
    "/staff/bouquets/new, /staff/bouquets/new"
  })
  void スタッフは_開こうとした画面へ戻る(String opened, String expected) {
    Credentials staff = testAccounts.staff("zenbu@example.com", Role.values());
    HttpBrowser browser = new HttpBrowser(port);

    Page moved = browser.get(opened);

    assertThat(moved.location()).isEqualTo("/staff/login?return=" + encoded(expected));
    Page form = browser.get(moved.location());
    assertThat(form.body()).doesNotContain(EXPIRED);
    assertThat(form.field("return")).isEqualTo(expected);
    assertThat(login(browser, "/staff/login", staff, form.field("return"))).isEqualTo(expected);
  }

  @ParameterizedTest
  @CsvSource({
    "/staff/items, /staff/items/new",
    "/staff/items/12, /staff/items/12/edit",
    "/staff/bouquets, /staff/bouquets/new",
    "/staff/bouquets/12, /staff/bouquets/12/edit",
    "/staff/bouquets/12/rows, /staff/bouquets/12/edit",
    "/staff/bouquets/12/sale-status, /staff/bouquets",
    "/staff/bouquets/rows, /staff/bouquets/new"
  })
  void スタッフの送信の途中で切れたら_入力の画面へ戻る(String sent, String expected) {
    HttpBrowser browser =
        new HttpBrowser(port).withSession(testAccounts.loggedInStaff(Role.values()));
    browser.get("/login");
    testClock.set(TestClock.DEFAULT_NOW.plusHours(2));

    assertThat(browser.post(sent, "name", "赤バラ").location())
        .isEqualTo("/staff/login?return=" + encoded(expected) + "&notice=expired");
    assertThat(countOf("catalog.bouquet")).isEqualTo(1);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "https://example.com/",
        "//example.com",
        "/\\example.com",
        "/orders/%30%31",
        "/staff/orders",
        "/orders/new?bouquetId=x",
        "/login"
      })
  void 表にない戻り先は_画面にも書かず_商品一覧を開く(String sent) {
    Credentials taro = testAccounts.customer("例 太郎", "taro@example.com");
    HttpBrowser browser = new HttpBrowser(port);

    for (String path : new String[] {"/login", "/register"}) {
      assertThat(browser.get(path + "?return=" + encoded(sent)).field("return")).isEmpty();
    }
    assertThat(login(browser, "/login", taro, sent)).isEqualTo("/");
  }

  @Test
  void ログインの種類が違う戻り先は_スタッフのログインでも捨てる() {
    Credentials clerk = testAccounts.staff("juchu@example.com", Role.ORDER_CLERK);
    HttpBrowser browser = new HttpBrowser(port);

    assertThat(login(browser, "/staff/login", clerk, "/orders/new?bouquetId=1"))
        .isEqualTo("/staff/orders");
  }

  @Test
  void 戻った先でも_本人と花束を確かめる() {
    HttpBrowser browser = new HttpBrowser(port);
    Credentials taro = testAccounts.customer("例 太郎", "taro@example.com");
    shop.orders(1);
    jdbc.update("update ordering.customer_order set customer_id = 999");

    assertThat(browser.get(login(browser, "/login", taro, "/orders/00001")).status())
        .isEqualTo(404);
    assertThat(browser.get(login(browser, "/login", taro, "/orders/new?bouquetId=9")).status())
        .isEqualTo(404);
    jdbc.update("update catalog.bouquet set sale_status = 'STOPPED'");
    assertThat(browser.get(login(browser, "/login", taro, "/orders/new?bouquetId=1")).status())
        .isEqualTo(404);
  }

  @Test
  void 会員登録とログインの間でも_戻り先を引き継ぐ() {
    String order = "/orders/new?bouquetId=" + bouquetId;
    HttpBrowser browser = new HttpBrowser(port);

    Page login = browser.get("/login?return=" + encoded(order));
    assertThat(login.body())
        .contains("「記念日のバラ」の注文に進むには、ログインしてください。", "/register?return=" + encoded(order));
    Page register = browser.get("/register?return=" + encoded(order));
    assertThat(register.field("return")).isEqualTo(order);
    var registration = testAccounts.registration("例 太郎", "taro@example.com");
    Page registered =
        browser.post(
            "/register",
            "return",
            order,
            "name",
            registration.name(),
            "email",
            registration.email(),
            "phone",
            registration.phone(),
            "password",
            registration.password());
    assertThat(registered.location()).isEqualTo(order);
  }

  @ParameterizedTest
  @CsvSource({"/, 200", "/login, 200", "/register, 200", "/staff/login, 200"})
  void 切れたログインで開いても_ログインしていない人と同じ画面を出す(String path, int status) {
    HttpBrowser browser = new HttpBrowser(port).withSession(testAccounts.loggedInCustomer());
    testClock.set(TestClock.DEFAULT_NOW.plusHours(2));

    Page page = browser.get(path);

    assertThat(page.status()).isEqualTo(status);
    assertThat(page.body()).doesNotContain("例 太郎", "data-session", EXPIRED);
  }

  @Test
  void 得意先はスタッフの画面で_スタッフは注文の画面で_それぞれのログインへ進み_今のログインは残る() {
    SessionToken customer = testAccounts.loggedInCustomer();
    SessionToken staff = testAccounts.loggedInStaff(Role.values());

    assertThat(new HttpBrowser(port).withSession(customer).get("/staff/orders").location())
        .isEqualTo("/staff/login?return=" + encoded("/staff/orders"));
    assertThat(new HttpBrowser(port).withSession(staff).get("/orders/new?bouquetId=1").location())
        .isEqualTo("/login?return=" + encoded("/orders/new?bouquetId=1"));

    assertThat(new HttpBrowser(port).withSession(customer).get("/session").status()).isEqualTo(200);
    assertThat(new HttpBrowser(port).withSession(staff).get("/session").status()).isEqualTo(200);
  }

  @ParameterizedTest
  @ValueSource(strings = {"/login", "/staff/login"})
  void 五回目の失敗から_止めている文章を出す(String path) {
    HttpBrowser browser = new HttpBrowser(port);

    for (int i = 1; i <= 6; i++) {
      Page page = browser.post(path, "email", "taro@example.com", "password", "chigau-aikotoba");
      assertThat(page.status()).isEqualTo(422);
      assertThat(page.body())
          .contains(
              i < 5 ? "メールアドレスまたはパスワードが違います。" : "続けて失敗したため、ログインを止めています。15 分ほどたってから、もう一度お試しください。");
      assertThat(page.field("email")).isEqualTo("taro@example.com");
      assertThat(page.field("password")).isEmpty();
    }
  }

  private static String login(
      HttpBrowser browser, String path, Credentials credentials, String returnTo) {
    browser.get(path); // 印はログインのたびに変わるので、新しい印を受け取る
    return browser
        .post(
            path,
            "return",
            returnTo,
            "email",
            credentials.email(),
            "password",
            credentials.password())
        .location();
  }

  private static String encoded(String address) {
    return URLEncoder.encode(address, StandardCharsets.UTF_8);
  }
}
