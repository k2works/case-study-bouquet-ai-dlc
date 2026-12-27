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
}
