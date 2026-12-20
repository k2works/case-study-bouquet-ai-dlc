package com.bouquet;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.accounts.screen.Credentials;
import com.bouquet.accounts.screen.CustomerRegistration;
import com.bouquet.shared.Role;
import com.bouquet.testing.BrokenInsert;
import com.bouquet.testing.Concurrently;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.HttpBrowser;
import com.bouquet.testing.HttpBrowser.Page;
import com.bouquet.testing.TestAccounts;
import com.bouquet.testing.TestClock;
import com.bouquet.testing.TestPostgres;
import com.bouquet.testing.TestShop;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/**
 * ログとアドレスに、個人情報と秘密の値が出ないことを確かめます（NFR6.1、NFR6.2、BR1.4、NFR10.3、NFR10.5）。
 *
 * <p>失敗したときに出すのは項目の名前だけです。見つかった値は出しません。
 */
@Tag("u1")
@ExtendWith(OutputCaptureExtension.class)
class PrivacyTest extends DatabaseTest {

  private static final String NAME = "例示原 登録太郎";
  private static final String EMAIL = "himitsu-taro@example.com";
  private static final String PHONE = "000-1234-9999";

  @Autowired private TestAccounts testAccounts;
  @Autowired private TestShop shop;

  private final Map<String, String> secrets = new LinkedHashMap<>();
  private CustomerRegistration registration;
  private long bouquetId;

  @BeforeEach
  void 入力する値を決める() {
    bouquetId = shop.bouquet("記念日のバラ", 5000);
    CustomerRegistration generated = testAccounts.registration(NAME, EMAIL);
    registration = new CustomerRegistration(NAME, EMAIL, PHONE, generated.password());
    secrets.put("氏名", NAME);
    secrets.put("メールアドレス", "himitsu-taro");
    secrets.put("電話番号", PHONE);
    secrets.put("パスワード", registration.password());
    secrets.put("届け先の氏名", "例 花子");
    secrets.put("届け先の住所", "例町 1-2-3");
    secrets.put("届け先の電話番号", "000-0000-0002");
    secrets.put("お届けメッセージ", "お誕生日おめでとう");
  }

  @Test
  void 主な流れと故障の後で_ログにもアドレスにも出ない(CapturedOutput output) {
    HttpBrowser browser = new HttpBrowser(port);
    Page registered = register(browser);
    // 印はログインのたびに変わるので、画面を開いて新しい印を受け取ります
    browser.get("/orders/new?bouquetId=" + bouquetId);
    Page confirmation =
        browser.post("/orders/confirm?bouquetId=" + bouquetId, TestShop.orderEntry(bouquetId));
    secrets.put("確定用の番号", confirmation.field("submissionKey"));
    secrets.put("ログインの番号", browser.cookie(HttpBrowser.SESSION_COOKIE).orElseThrow());
    secrets.put("CSRF の印", browser.cookie("XSRF-TOKEN").orElseThrow());
    String[] order =
        Stream.concat(
                Stream.of(TestShop.orderEntry(bouquetId)),
                Stream.of("submissionKey", confirmation.field("submissionKey")))
            .toArray(String[]::new);
    try (var _ = new BrokenInsert(jdbc, "ordering.customer_order", "true")) {
      assertThat(browser.post("/orders", order).status()).isEqualTo(500);
    }
    Page placed = browser.post("/orders", order);
    assertThat(browser.get(placed.location()).status()).isEqualTo(200);
    browser.post("/login", "email", EMAIL, "password", "chigau-aikotoba");

    assertThat(output).contains("kind=request", "kind=refusal", "kind=fault");
    assertNoSecretsIn(output.getAll());
    assertNoSecretsIn(
        URLDecoder.decode(registered.location() + placed.location(), StandardCharsets.UTF_8));
  }

  @Test
  @Tag("u2")
  void 失敗と停止と期限切れと延長とログアウトの後で_ログにもアドレスにも出ない(CapturedOutput output) {
    HttpBrowser browser = new HttpBrowser(port);
    List<Page> pages = new ArrayList<>();
    pages.add(register(browser));
    browser.get("/login"); // 印は登録のたびに変わるので、新しい印を受け取る
    pages.add(register(browser)); // 登録済み
    pages.add(browser.post("/register", "name", NAME, "email", "himitsu-taro", "password", "a"));
    secrets.put("ログインの番号", browser.cookie(HttpBrowser.SESSION_COOKIE).orElseThrow());
    pages.add(browser.post("/session/extend"));
    for (int i = 0; i < 6; i++) {
      pages.add(
          new HttpBrowser(port).post("/login", "email", EMAIL, "password", "chigau-aikotoba"));
    }
    secrets.put(
        "変えたメールアドレス",
        jdbc.queryForObject("select email_key from accounts.login_failure", String.class));
    secrets.put("失敗の記録の鍵", TestPostgres.LOGIN_FAILURE_KEY);
    secrets.put("入れたパスワード", "chigau-aikotoba");
    testClock.set(TestClock.DEFAULT_NOW.plusHours(3));
    pages.add(browser.get("/orders/new?bouquetId=" + bouquetId));
    pages.add(browser.get("/session"));
    pages.add(browser.post("/logout"));
    HttpBrowser staff = new HttpBrowser(port).withSession(testAccounts.loggedInStaff(Role.FLORIST));
    jdbc.update("update accounts.staff_member set active = false");
    pages.add(staff.get("/staff/bouquets/new"));

    assertThat(output)
        .contains("reason=CREDENTIALS_MISMATCH", "reason=LOGIN_STOPPED", "reason=SESSION_EXPIRED")
        .contains("email:DUPLICATE")
        .containsOnlyOnce("type=LOGIN_LOCKED account=CUSTOMER")
        .containsOnlyOnce("type=STAFF_INACTIVE");
    assertNoSecretsIn(output.getAll());
    pages.forEach(
        page -> assertNoSecretsIn(URLDecoder.decode(page.location(), StandardCharsets.UTF_8)));
  }

  @Test
  void メールアドレスを同時に登録して重なっても_ログに出ない(CapturedOutput output) throws InterruptedException {
    List<Integer> statuses =
        Concurrently.run(
            5,
            () -> {
              HttpBrowser browser = new HttpBrowser(port);
              return register(browser).status();
            });

    assertThat(statuses).containsOnlyOnce(302).contains(422);
    assertNoSecretsIn(output.getAll());
  }

  @Test
  void 壊れた入力を送っても_値がログに出ない(CapturedOutput output) {
    String broken = "kowareta-atai";
    secrets.put("壊れた入力", broken);
    HttpBrowser browser = new HttpBrowser(port).withSession(testAccounts.loggedInCustomer());
    HttpBrowser staff =
        new HttpBrowser(port).withSession(testAccounts.loggedInStaff(Role.values()));

    browser.get("/orders/" + broken);
    browser.get("/" + broken);
    browser.get("/assets/" + broken + ".css");
    browser.get("/orders/new?bouquetId=" + broken);
    browser.get("/login;x=" + broken);
    browser.post("/orders/confirm", "bouquetId", broken, "deliveryDate", broken, broken, "x");
    browser.post("/orders", "recipientName", broken.repeat(50), "submissionKey", broken);
    browser.post("/login", "email", broken + "\u0000", "password", broken);
    staff.post("/staff/items", "name", "\u0007" + broken, "shelfLifeDays", broken);
    staff.post("/staff/bouquets", "itemId", broken, "quantity", broken);
    staff.post("/staff/bouquets/rows", "change", broken);
    for (String target : List.of(broken, "1")) {
      staff.get("/staff/items/" + target + "/edit?" + broken + "=1");
      staff.get("/staff/bouquets/" + target + "/edit");
      staff.post("/staff/items/" + target, "name", broken, "revision", broken);
      staff.post("/staff/items/" + target, "name", broken, "revision", "1");
      staff.post("/staff/bouquets/" + target, "name", broken, "price", broken, "revision", "1");
      staff.post("/staff/bouquets/" + target + "/rows", "change", broken);
      staff.post("/staff/bouquets/" + target + "/sale-status", "saleStatus", broken);
    }
    staff.get("/staff/bouquets?" + broken + "=" + broken);
    // 途中で切れた % の並び
    Page malformed = browser.postRaw("/login", "email=" + broken + "%E3%8&_csrf=%zz" + broken);

    assertThat(malformed.status()).isIn(400, 403);
    assertThat(output).contains("kind=request");
    assertNoSecretsIn(output.getAll());
  }

  @Test
  void 大きすぎる送信は_値を残さずに断る(CapturedOutput output) {
    secrets.put("大きな入力", "aaaaaaaa");

    Page page = new HttpBrowser(port).postRaw("/login", "email=" + "a".repeat(1_500_000));

    assertThat(page.status()).isIn(400, 403, 413);
    assertNoSecretsIn(output.getAll());
  }

  @Test
  void 呼び出しのログは_アドレスの型と結果だけを残す(CapturedOutput output) {
    HttpBrowser browser = new HttpBrowser(port).withSession(testAccounts.loggedInCustomer());

    browser.get("/orders/00123?himitsu=1");
    browser.get("/unknown/address");

    assertThat(output.getAll())
        .containsPattern(
            "requestId=[0-9a-z]{8} .*kind=request method=GET address=/orders/\\{orderNumber}"
                + " status=404 millis=[0-9]+")
        .contains("kind=request method=GET address=不明 status=404")
        .doesNotContain("himitsu", "unknown/address");
  }

  private Page register(HttpBrowser browser) {
    Credentials credentials = new Credentials(registration.email(), registration.password());
    return browser.post(
        "/register",
        "name",
        registration.name(),
        "email",
        credentials.email(),
        "phone",
        registration.phone(),
        "password",
        credentials.password());
  }

  private void assertNoSecretsIn(String text) {
    assertThat(
            secrets.entrySet().stream()
                .filter(secret -> text.contains(secret.getValue()))
                .map(Map.Entry::getKey))
        .as("出てしまった項目")
        .isEmpty();
  }
}
