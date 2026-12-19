package com.bouquet;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.bouquet.accounts.screen.Credentials;
import com.bouquet.shared.Role;
import com.microsoft.playwright.Page;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * 画面と保存の速さを測ります（NFR1.1、NFR1.2、performance-design.md）。
 *
 * <p>単品 50 件、花束 20 件、受注 100 件を入れ、30 回温めた後に 100 回測ります。操作したときから表示し終わる（load）までの時間の、小さい順で 95 番目が 1
 * 秒以内であることを確かめます。ふだんのテストと CI では動かしません。
 */
@Tag("u1")
@Tag("speed")
class SpeedTest extends BrowserTest {

  private static final int WARM_UP = 30;
  private static final int MEASURED = 100;
  private static final double LIMIT_MS = 1000;

  private final SoftAssertions softly = new SoftAssertions();
  private final AtomicInteger serial = new AtomicInteger();
  private long bouquetId;

  @BeforeEach
  void データを入れる() {
    for (int i = 1; i <= 20; i++) {
      bouquetId = shop.bouquet("花束 " + i, 3000 + i);
    }
    for (int i = 1; i <= 30; i++) {
      shop.item("単品 " + i);
    }
    shop.orders(100);
  }

  @Test
  void 得意先向けの画面と保存() {
    Credentials taro = testAccounts.customer("例 太郎", "taro@example.com");
    Page visitor = open(PHONE_WIDTH);
    measureScreen("S-01 商品一覧", visitor, "/");
    measureScreen("S-08 ログイン", visitor, "/login" + returnToOrder());
    measureScreen("S-09 会員登録", visitor, "/register" + returnToOrder());
    measureSave("ログインする", visitor, "login", "to-confirm", () -> toLogin(visitor, taro));
    measureSave("会員登録をする", visitor, "register", "to-confirm", () -> toRegister(visitor));

    Page customer = open(PHONE_WIDTH, testAccounts.loggedInCustomer("例 次郎", "jiro@example.com"));
    String input = "/orders/new?bouquetId=" + bouquetId;
    measureScreen("S-02a 注文の入力", customer, input);
    measureSave(
        "S-02b 内容の確認へ進む",
        customer,
        "to-confirm",
        "place-order",
        () -> {
          customer.navigate(input);
          fillOrder(customer);
        });
    measureSave(
        "注文を確定する",
        customer,
        "place-order",
        "order-number",
        () -> {
          customer.navigate(input);
          fillOrder(customer);
          customer.getByTestId("to-confirm").click();
          assertThat(customer.getByTestId("place-order")).isVisible();
        });
    String done = customer.url();
    measureScreen("S-02c 注文の完了", customer, done);
    softly.assertAll();
  }

  @Test
  void スタッフ向けの画面と保存() {
    Credentials all = testAccounts.staff("zenbu@example.com", Role.values());
    Page visitor = open(DESKTOP_WIDTH);
    measureScreen("S-10 スタッフのログイン", visitor, "/staff/login");
    measureSave(
        "スタッフがログインする",
        visitor,
        "login",
        "operator-name",
        () -> {
          visitor.context().clearCookies();
          visitor.navigate("/staff/login");
          fillCredentials(visitor, all);
        });

    Page staff = open(DESKTOP_WIDTH, testAccounts.loggedInStaff(Role.values()));
    measureScreen("S-03 受注一覧", staff, "/staff/orders");
    measureScreen("S-04 単品の一覧", staff, "/staff/items");
    measureScreen("S-04b 単品の登録", staff, "/staff/items/new");
    measureScreen("S-05b 花束の登録", staff, "/staff/bouquets/new");
    measureSave("花束を保存する", staff, "save", "registered", () -> toBouquet(staff));
    measureSave("単品を保存する", staff, "save", "registered", () -> toItem(staff));
    softly.assertAll();
  }

  private void toLogin(Page page, Credentials credentials) {
    page.context().clearCookies();
    page.navigate("/login" + returnToOrder());
    fillCredentials(page, credentials);
  }

  /** 選んだ花束の注文へ戻る、戻り先の値です。 */
  private String returnToOrder() {
    return "?return=%2Forders%2Fnew%3FbouquetId%3D" + bouquetId;
  }

  private static void fillCredentials(Page page, Credentials credentials) {
    page.getByTestId("email").fill(credentials.email());
    page.getByTestId("password").fill(credentials.password());
  }

  private void toRegister(Page page) {
    page.context().clearCookies();
    page.navigate("/register" + returnToOrder());
    page.getByTestId("name").fill("例 三郎");
    page.getByTestId("email").fill("saburo-" + serial.incrementAndGet() + "@example.com");
    page.getByTestId("phone").fill("000-0000-0003");
    page.getByTestId("password").fill("rei-no-aikotoba");
  }

  private void toBouquet(Page page) {
    page.navigate("/staff/bouquets/new");
    page.getByTestId("name").fill("新しい花束 " + serial.incrementAndGet());
    page.getByTestId("price").fill("5000");
    new Hands.Mouse(page).choose("item", "単品 1");
    page.getByTestId("quantity").fill("10");
  }

  private void toItem(Page page) {
    page.navigate("/staff/items/new");
    page.getByTestId("name").fill("新しい単品 " + serial.incrementAndGet());
    page.getByTestId("shelfLifeDays").fill("5");
    page.getByTestId("purchaseUnit").fill("10");
    page.getByTestId("leadTimeDays").fill("2");
    page.getByTestId("supplierName").fill("A 生花");
  }

  private void measureScreen(String name, Page page, String path) {
    measure(name, () -> {}, () -> page.navigate(path), () -> {});
  }

  /** ボタンを押してから、次の画面の load までを測ります。次の画面にあるはずの部品で、うまくいったことも確かめます。 */
  private void measureSave(
      String name, Page page, String button, String expected, Runnable prepare) {
    AtomicBoolean loaded = new AtomicBoolean();
    page.onLoad(_ -> loaded.set(true));
    measure(
        name,
        () -> {
          prepare.run();
          loaded.set(false);
        },
        () -> {
          page.getByTestId(button).click();
          page.waitForCondition(loaded::get);
        },
        () -> assertThat(page.getByTestId(expected)).isVisible());
  }

  private void measure(String name, Runnable prepare, Runnable operation, Runnable check) {
    double[] times = new double[MEASURED];
    for (int i = -WARM_UP; i < MEASURED; i++) {
      prepare.run();
      long start = System.nanoTime();
      operation.run();
      double time = (System.nanoTime() - start) / 1_000_000.0;
      check.run();
      if (i >= 0) {
        times[i] = time;
      }
    }
    Arrays.sort(times);
    double p95 = times[MEASURED * 95 / 100 - 1];
    System.out.printf(
        "速さ | %s | 中央 %.0f ms | 95 番目 %.0f ms | 最大 %.0f ms%n",
        name, times[MEASURED / 2 - 1], p95, times[MEASURED - 1]);
    softly.assertThat(p95).as(name + " の 95 番目の時間（ミリ秒）").isLessThanOrEqualTo(LIMIT_MS);
  }
}
