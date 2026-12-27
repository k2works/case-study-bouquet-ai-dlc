package bouquet.demo;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import bouquet.testing.WebClient;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@Tag("demo")
@DisplayName("デモ起動（プロファイル demo）")
class DemoDataTest {
  private static final String START = "2026-04-01T01:00:00Z";

  @TempDir private Path work;

  private final TestDatabase database = TestDatabase.migrated();

  private TestApp demo() {
    return TestApp.web(
        database.owner(),
        new TestClock(START),
        "spring.profiles.active=demo",
        "bouquet.log-directory=" + work.resolve("logs"),
        "bouquet.photo-directory=" + work.resolve("photos"),
        "bouquet.ledger.directory=" + work.resolve("ledger"),
        "bouquet.backup.directory=" + work.resolve("backups"));
  }

  private int count(String table) {
    return database.asOwner().sql("SELECT count(*) FROM " + table).query(Integer.class).single();
  }

  @Test
  @DisplayName("架空の単品、商品、在庫、入荷予定、受注を作り、ログインの画面に担当者の値を入れて見せる")
  void preparesFictionalData() {
    try (var app = demo()) {
      assertThat(count("supplier")).isEqualTo(2);
      assertThat(count("item")).isEqualTo(6);
      assertThat(count("product")).isEqualTo(5);
      assertThat(count("stock_lot")).isEqualTo(12);
      assertThat(count("purchase_order")).isEqualTo(6);
      assertThat(count("planned_arrival")).isEqualTo(6);
      assertThat(count("shop_order")).isPositive();
      assertThat(count("planned_use")).isPositive();

      var login = app.get(DemoLogin.class);
      var page = new WebClient(app.port()).get("/login");
      assertThat(page.statusCode()).isEqualTo(200);
      assertThat(page.body()).contains("value=\"demo\"", "value=\"" + login.password() + "\"");
    }
  }

  @Test
  @DisplayName("ログインの画面に入っている値で、そのままログインでき、仮のパスワードの変更は求められない")
  void logsInWithPrefilledValues() {
    try (var app = demo()) {
      var login = app.get(DemoLogin.class);
      var client = new WebClient(app.port());

      var response = client.logIn(login.staffId(), login.password());

      assertThat(response.statusCode()).isEqualTo(303);
      assertThat(WebClient.locationOf(response)).isNotEqualTo("/password");
      assertThat(client.get(WebClient.locationOf(response)).statusCode()).isEqualTo(200);
      assertThat(client.get("/basic-info/products").body()).contains("記念日の赤バラ花束");
      assertThat(client.get("/forecast").body()).contains("赤バラ");
    }
  }

  @Test
  @DisplayName("起動のたびに、前のデータを消して作り直す。2 回続けても、数は増えず、パスワードは変わる")
  void rebuildsOnEveryStart() {
    String first;
    try (var app = demo()) {
      first = app.get(DemoLogin.class).password();
    }
    try (var app = demo()) {
      assertThat(app.get(DemoLogin.class).password()).isNotEqualTo(first);
      assertThat(count("item")).isEqualTo(6);
      assertThat(count("stock_lot")).isEqualTo(12);
      assertThat(count("staff_member")).isEqualTo(1);
      assertThat(count("customer")).isEqualTo(1);
      assertThat(
              database
                  .asOwner()
                  .sql("SELECT last_number FROM purchase_number_counter")
                  .query(Integer.class)
                  .single())
          .isEqualTo(6);
    }
  }

  @Test
  @DisplayName("通常の起動（プロファイル demo なし）では、何も作らず、ログインの画面にも値を入れない")
  void doesNothingWithoutDemoProfile() {
    try (var app =
        TestApp.web(
            database.owner(),
            new TestClock(START),
            "bouquet.log-directory=" + work.resolve("logs"),
            "bouquet.photo-directory=" + work.resolve("photos"))) {
      assertThat(count("item")).isZero();
      assertThat(count("staff_member")).isZero();
      assertThat(app.context().getBeansOfType(DemoLogin.class)).isEmpty();
      var page = new WebClient(app.port()).get("/login").body();
      assertThat(page).doesNotContain("value=\"demo\"");
    }
  }

  @Test
  @DisplayName("お客様向けのログインの画面に架空の得意先の値が入っていて、そのままログインし、花束と注文の履歴が見える")
  void customerSideWorksWithPrefilledValues() {
    try (var app = demo()) {
      var login = app.get(DemoLogin.class);
      var client = new WebClient(app.port());

      var page = client.get("/shop/login");
      assertThat(page.statusCode()).isEqualTo(200);
      assertThat(page.body())
          .contains(
              "value=\"" + login.customerEmail() + "\"",
              "value=\"" + login.customerPassword() + "\"");

      var response =
          client.post(
              "/shop/login", "email", login.customerEmail(), "password", login.customerPassword());
      assertThat(response.statusCode()).isEqualTo(303);

      var products = client.get("/shop/products");
      assertThat(products.statusCode()).isEqualTo(200);
      assertThat(products.body()).contains("記念日の赤バラ花束");
      var orders = client.get("/shop/orders");
      assertThat(orders.statusCode()).isEqualTo(200);
      assertThat(orders.body()).contains("記念日の赤バラ花束");
      assertThat(client.get("/shop").statusCode()).isEqualTo(303);

      var detail = client.get("/shop/products/ANNIVERSARY-RED");
      assertThat(detail.statusCode()).isEqualTo(200);
      assertThat(detail.body()).contains("記念日の赤バラ花束");
      assertThat(client.get("/shop/order?product=ANNIVERSARY-RED").statusCode()).isEqualTo(200);

      var before = count("shop_order");
      var placed = false;
      for (var day = 4; day < 30 && !placed; day++) {
        var date = java.time.LocalDate.of(2026, 4, 1).plusDays(day).toString();
        var fields =
            new String[] {
              "productCode", "ANNIVERSARY-RED",
              "deliveryDate", date,
              "recipientName", "届け先 太郎",
              "recipientAddress", "東京都千代田区 1-1",
              "recipientPhone", "03-1234-5678",
              "senderName", "例 一郎",
              "message", "おめでとう"
            };
        var review = client.post("/shop/order/review", fields);
        if (review.statusCode() != 200) {
          continue;
        }
        var key = java.util.regex.Pattern.compile("name=\"submissionKey\"[^>]*value=\"([^\"]+)\"");
        var matcher = key.matcher(review.body());
        assertThat(matcher.find()).isTrue();
        var withKey = new String[fields.length + 2];
        withKey[0] = "submissionKey";
        withKey[1] = matcher.group(1);
        System.arraycopy(fields, 0, withKey, 2, fields.length);
        var confirmed = client.post("/shop/order", withKey);
        placed = confirmed.statusCode() == 303;
      }
      assertThat(placed).isTrue();
      assertThat(count("shop_order")).isEqualTo(before + 1);
    }
  }
}
