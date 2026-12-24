package bouquet.customerweb;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.testing.Fixtures;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import bouquet.testing.WebClient;
import java.net.http.HttpResponse;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u5")
@DisplayName("得意先の入口（C1 から C4、NFR3.1、NFR3.3、NFR3.21、NFR3.28、NFR3.29）")
class CustomerEntryTest {
  private static final String PASSWORD = "とても長いパスワード 12345";
  private static final Pattern KEY =
      Pattern.compile("name=\"submissionKey\"[^>]*value=\"([^\"]+)\"");

  private static TestDatabase database;
  private static TestApp app;
  private static TestClock clock;

  @BeforeAll
  static void start() {
    database = TestDatabase.migrated();
    clock = new TestClock("2026-04-01T00:15:00Z");
    app = TestApp.web(database.app(), clock);
  }

  @AfterAll
  static void stop() {
    app.close();
  }

  @BeforeEach
  void prepare() {
    var owner = database.asOwner();
    Fixtures.clearBusinessData(owner);
    clock.set("2026-04-01T00:15:00Z");
    Fixtures.item(owner, "BA001", 5);
    owner
        .sql(
            "INSERT INTO stock_lot (lot_id, item_code, arrival_date, expiry_date,"
                + " received_quantity, remaining_quantity, origin, purchase_number)"
                + " VALUES ('L1', 'BA001', '2026-04-01', '2026-04-06', 10, 10, 'initial', NULL)")
        .update();
    Fixtures.product(owner, "PR1", "BA001");
  }

  private WebClient registered(String email) {
    var browser = new WebClient(app.port());
    browser.get("/shop/register");
    var response =
        browser.post("/shop/register", "name", "山田 花子", "email", email, "password", PASSWORD);
    assertThat(response.statusCode()).isEqualTo(303);
    assertThat(WebClient.locationOf(response)).isEqualTo("/shop/products");
    // ログインの後は合言葉が新しくなる。次の操作の前に、画面を開いて受け取る。
    browser.get("/shop/products");
    return browser;
  }

  private static String keyOf(HttpResponse<String> page) {
    var matcher = KEY.matcher(page.body());
    assertThat(matcher.find()).isTrue();
    return matcher.group(1);
  }

  private static String[] order(String key, String date) {
    return new String[] {
      "submissionKey", key,
      "productCode", "PR1",
      "deliveryDate", date,
      "recipientName", "届け先 太郎",
      "recipientAddress", "東京都千代田区 1-1",
      "recipientPhone", "03-1234-5678",
      "senderName", "贈り主 花子",
      "message", "おめでとう"
    };
  }

  @Test
  @DisplayName("ログインなしで開くと、ログインの画面へ進む。ログインの画面と登録の画面は開ける")
  void requiresLogin() {
    var browser = new WebClient(app.port());

    var response = browser.get("/shop/products");

    assertThat(response.statusCode()).isEqualTo(303);
    assertThat(WebClient.locationOf(response)).startsWith("/shop/login?reason=not-logged-in");
    assertThat(browser.get("/shop/login").statusCode()).isEqualTo(200);
    assertThat(browser.get("/shop/register").body()).contains("カード情報はお預かりしません");
    assertThat(browser.get("/shop/orders/O000001").statusCode()).isEqualTo(303);
  }

  @Test
  @DisplayName("登録すると、そのままログインした状態で花束の一覧が開く。Cookie は HttpOnly、SameSite=Lax、/shop だけ")
  void registers() {
    var browser = new WebClient(app.port());
    browser.get("/shop/register");

    var response =
        browser.post(
            "/shop/register", "name", "山田 花子", "email", "hanako@example.com", "password", PASSWORD);

    assertThat(response.statusCode()).isEqualTo(303);
    var cookies = response.headers().allValues("Set-Cookie");
    assertThat(cookies)
        .anySatisfy(cookie ->
            assertThat(cookie)
                .startsWith("bouquet_pure_customer=")
                .contains("HttpOnly")
                .contains("SameSite=Lax")
                .contains("Path=/shop"));
    var list = browser.get("/shop/products");
    assertThat(list.statusCode()).isEqualTo(200);
    assertThat(list.body()).contains("花束 PR1").contains("山田 花子");
    assertThat(list.headers().firstValue("Referrer-Policy")).contains("no-referrer");
    assertThat(list.headers().firstValue("Cache-Control")).contains("no-store");
    assertThat(list.headers().firstValue("Content-Security-Policy").orElse(""))
        .contains("script-src 'self'");
  }

  @Test
  @DisplayName("登録済みのアドレスでの登録は、新しい登録を作らず、ログインか店への連絡を案内する")
  void emailTaken() {
    registered("same@example.com");
    var other = new WebClient(app.port());
    other.get("/shop/register");

    var response =
        other.post(
            "/shop/register", "name", "別の人", "email", "SAME@example.com", "password", PASSWORD);

    assertThat(response.statusCode()).isEqualTo(409);
    assertThat(response.body()).contains("すでに登録されています");
    assertThat(
            database.asOwner().sql("SELECT count(*) FROM customer").query(Integer.class).single())
        .isEqualTo(1);
  }

  @Test
  @DisplayName("ログインの誤りは、どちらが違うかを示さない。5 回続けて失敗すると 15 分入れない")
  void loginFailureAndLock() {
    registered("lock@example.com");
    var browser = new WebClient(app.port());
    browser.get("/shop/login");

    var wrongEmail =
        browser.post("/shop/login", "email", "nobody@example.com", "password", PASSWORD);
    var wrongPassword =
        browser.post("/shop/login", "email", "lock@example.com", "password", "ちがうパスワード 123456");

    assertThat(wrongEmail.statusCode()).isEqualTo(401);
    assertThat(wrongPassword.statusCode()).isEqualTo(401);
    assertThat(wrongEmail.body()).contains("メールアドレスかパスワードが違います");
    assertThat(wrongPassword.body()).contains("メールアドレスかパスワードが違います");
    // すでに 1 回失敗している。あと 4 回で合わせて 5 回になり、鍵がかかる。
    for (var i = 0; i < 4; i++) {
      browser.post("/shop/login", "email", "lock@example.com", "password", "ちがうパスワード 123456");
    }
    var locked = browser.post("/shop/login", "email", "lock@example.com", "password", PASSWORD);
    assertThat(locked.body()).contains("15 分間ログインできません");
  }

  @Test
  @DisplayName("60 分操作がないとログインが切れ、ログインし直すと入力の途中の内容が残っている")
  void idleExpiryKeepsDraft() {
    var browser = registered("idle@example.com");
    browser.post(
        "/shop/order/draft",
        "productCode",
        "PR1",
        "deliveryDate",
        "2026-04-05",
        "recipientName",
        "下書きの名前",
        "recipientAddress",
        "",
        "recipientPhone",
        "",
        "senderName",
        "",
        "message",
        "");
    clock.advance(java.time.Duration.ofMinutes(61));

    var expired = browser.get("/shop/order");
    assertThat(expired.statusCode()).isEqualTo(303);
    assertThat(WebClient.locationOf(expired)).contains("reason=session-expired");
    browser.get("/shop/login");
    browser.post("/shop/login", "email", "idle@example.com", "password", PASSWORD);

    var again = browser.get("/shop/order");
    assertThat(again.statusCode()).isEqualTo(200);
    assertThat(again.body()).contains("下書きの名前");
  }

  @Test
  @DisplayName("花束の詳細は暦を示し、単品の名前を含まない。注文できない商品は見つからない")
  void productDetail() {
    var browser = registered("detail@example.com");

    var detail = browser.get("/shop/products/PR1");

    assertThat(detail.statusCode()).isEqualTo(200);
    assertThat(detail.body()).contains("お届け日を選ぶ").contains("2026-04-03").contains("お受けできます");
    assertThat(detail.body()).doesNotContain("BA001").doesNotContain("数量");
    assertThat(browser.get("/shop/products/NONE").statusCode()).isEqualTo(404);
  }

  @Test
  @DisplayName("入力、確かめ、確定、完了、履歴の流れ。確定の画面は開くたびに新しい送信の番号を持つ。再送しても注文は 1 件")
  void orderFlow() {
    var browser = registered("flow@example.com");

    var invalid =
        browser.post(
            "/shop/order/review",
            "productCode",
            "PR1",
            "deliveryDate",
            "2026-04-03",
            "recipientName",
            "",
            "recipientAddress",
            "住所",
            "recipientPhone",
            "12",
            "senderName",
            "贈り主",
            "message",
            "");
    assertThat(invalid.statusCode()).isEqualTo(422);
    assertThat(invalid.body()).contains("お届け先のお名前を入れてください").contains("住所");

    var fields = order("", "2026-04-03");
    var review = browser.post("/shop/order/review", withoutKey(fields));
    assertThat(review.statusCode()).isEqualTo(200);
    assertThat(review.body()).contains("ご注文の内容を確かめる").contains("0312345678");
    var key = keyOf(review);
    assertThat(keyOf(browser.post("/shop/order/review", withoutKey(fields)))).isNotEqualTo(key);

    var confirmed = browser.post("/shop/order", order(key, "2026-04-03"));
    assertThat(confirmed.statusCode()).isEqualTo(303);
    var location = WebClient.locationOf(confirmed);
    assertThat(location).startsWith("/shop/orders/O000001");
    var again = browser.post("/shop/order", order(key, "2026-04-03"));
    assertThat(WebClient.locationOf(again)).startsWith("/shop/orders/O000001");

    var done = browser.get("/shop/orders/O000001?placed=1");
    assertThat(done.body())
        .contains("ご注文を受け付けました")
        .contains("O000001")
        .contains("花束 PR1")
        .contains("4月2日")
        .contains("受付済み");
    var history = browser.get("/shop/orders");
    assertThat(history.body()).contains("O000001").contains("お届け日の変更は、お電話で受け付けます");
    assertThat(
            database.asOwner().sql("SELECT count(*) FROM shop_order").query(Integer.class).single())
        .isEqualTo(1);
    assertThat(
            database
                .asOwner()
                .sql("SELECT count(*) FROM order_draft")
                .query(Integer.class)
                .single())
        .isZero();
  }

  private static String[] withoutKey(String[] fields) {
    return java.util.Arrays.copyOfRange(fields, 2, fields.length);
  }

  @Test
  @DisplayName("他人の注文の番号と、ない番号は、同じ「見つかりません」になる")
  void othersOrdersAreHidden() {
    var owner = registered("owner@example.com");
    var key = keyOf(owner.post("/shop/order/review", withoutKey(order("", "2026-04-03"))));
    owner.post("/shop/order", order(key, "2026-04-03"));
    var other = registered("other@example.com");

    var othersNumber = other.get("/shop/orders/O000001");
    var missing = other.get("/shop/orders/O000999");

    assertThat(othersNumber.statusCode()).isEqualTo(404);
    assertThat(missing.statusCode()).isEqualTo(404);
    var withoutNumber = "data-testid=\"request-number\">[^<]*<";
    assertThat(othersNumber.body().replaceAll(withoutNumber, ""))
        .isEqualTo(missing.body().replace("O000999", "O000001").replaceAll(withoutNumber, ""));
    assertThat(othersNumber.body()).doesNotContain("届け先 太郎");
    assertThat(missing.body()).contains("ご注文が見つかりません。").doesNotContain("HTTP Status");
    assertThat(other.get("/shop/orders").body()).contains("まだご注文はありません");
  }

  @Test
  @DisplayName("材料が足りなければ、確定せず、入力を残して近い日を示す")
  void unavailable() {
    var browser = registered("unavailable@example.com");
    database.asOwner().sql("UPDATE stock_lot SET remaining_quantity = 0").update();
    var key = keyOf(browser.post("/shop/order/review", withoutKey(order("", "2026-04-03"))));

    var response = browser.post("/shop/order", order(key, "2026-04-03"));

    assertThat(response.statusCode()).isEqualTo(409);
    assertThat(response.body()).contains("この日はお受けできません").contains("暦に戻って");
    assertThat(response.body()).doesNotContain("BA001");
    assertThat(
            database.asOwner().sql("SELECT count(*) FROM shop_order").query(Integer.class).single())
        .isZero();
    assertThat(browser.get("/shop/order").body()).contains("届け先 太郎");
  }

  @Test
  @DisplayName("合言葉のない操作は断る。社内の Cookie と得意先の Cookie は互いに使えない")
  void csrfAndSeparation() {
    var browser = registered("csrf@example.com");

    var withoutCsrf =
        browser.postWithoutCsrf("/shop/order/review", withoutKey(order("", "2026-04-03")));

    assertThat(withoutCsrf.statusCode()).isEqualTo(403);
    var staffPage = browser.get("/basic-info/products");
    assertThat(staffPage.statusCode()).isEqualTo(303);
    assertThat(WebClient.locationOf(staffPage)).startsWith("/login");
  }

  @Test
  @DisplayName("仮のパスワードで入ると、新しいパスワードを決めるまで、ほかの画面へ進めない")
  void temporaryPassword() {
    registered("temp@example.com");
    var customerId =
        database.asOwner().sql("SELECT customer_id FROM customer").query(String.class).single();
    var accounts = app.get(bouquet.accounts.CustomerAccounts.class);
    Fixtures.staff(database.asOwner(), "sato", "佐藤", false);
    var issued =
        accounts.issueTemporaryPassword(bouquet.shared.Actor.staff("sato", false), customerId, 1);
    assertThat(issued.isDone()).isTrue();
    var temporary = issued.value().password().reveal();

    var browser = new WebClient(app.port());
    browser.get("/shop/login");
    var login = browser.post("/shop/login", "email", "temp@example.com", "password", temporary);
    assertThat(WebClient.locationOf(login)).startsWith("/shop/password");
    var blocked = browser.get("/shop/products");
    assertThat(blocked.statusCode()).isEqualTo(303);
    assertThat(WebClient.locationOf(blocked)).startsWith("/shop/password");

    browser.get("/shop/password");
    var decided =
        browser.post(
            "/shop/password",
            "newPassword",
            "新しい長いパスワード 9876",
            "newPasswordAgain",
            "新しい長いパスワード 9876");

    assertThat(decided.statusCode()).isEqualTo(303);
    assertThat(browser.get("/shop/products").statusCode()).isEqualTo(200);
  }
}
