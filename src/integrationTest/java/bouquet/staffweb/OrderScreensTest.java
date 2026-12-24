package bouquet.staffweb;

import static bouquet.testing.WebClient.locationOf;
import static org.assertj.core.api.Assertions.assertThat;

import bouquet.testing.Fixtures;
import bouquet.testing.Staff;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import bouquet.testing.TestLog;
import bouquet.testing.WebClient;
import java.io.IOException;
import java.nio.file.Path;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@Tag("u5")
@DisplayName("受注の検索（S6）と得意先の検索、仮のパスワード（S9）（BR34.1、BR29.7、BR31.9、NFR5.10、NFR11.12）")
class OrderScreensTest {
  private static final String SECRET_WORD = "ひみつの検索語";
  private static final Pattern SHOWN =
      Pattern.compile("data-testid=\"temporary-password\">([^<]+)<");

  @TempDir private Path directory;

  private final TestDatabase database = TestDatabase.migrated();

  private static String enc(String value) {
    return java.net.URLEncoder.encode(value, java.nio.charset.StandardCharsets.UTF_8);
  }

  @Test
  @DisplayName("得意先は社内の画面を使えず、ログインなしでも使えない。担当者はだれでも使え、検索の語は記録に出ない")
  void searchesWithoutLeakingWords() throws IOException {
    var owner = database.asOwner();
    try (var app =
        TestApp.web(
            database.app(),
            new TestClock("2026-04-01T00:15:00Z"),
            "bouquet.log-directory=" + directory)) {
      Fixtures.clearBusinessData(owner);
      owner.sql("DELETE FROM staff_member").update();
      Staff.createSatoWithPassword(app);
      Staff.createWithPassword(app, "suzuki", "鈴木", false);
      Fixtures.item(owner, "BA001", 5);
      owner
          .sql(
              "INSERT INTO stock_lot (lot_id, item_code, arrival_date, expiry_date,"
                  + " received_quantity, remaining_quantity, origin, purchase_number)"
                  + " VALUES ('L1', 'BA001', '2026-04-01', '2026-04-06', 10, 10, 'initial', NULL)")
          .update();
      Fixtures.product(owner, "PR1", "BA001");
      var ordering = app.get(bouquet.ordering.Ordering.class);
      var customers = app.get(bouquet.accounts.CustomerAccounts.class);
      customers.register(
          "検索 太郎", "taro@example.com", new bouquet.shared.Secret("とても長いパスワード 12345"));
      var customerId = owner.sql("SELECT customer_id FROM customer").query(String.class).single();
      ordering
          .confirmOrder(
              bouquet.shared.Actor.customer(customerId),
              new bouquet.ordering.OrderRequest(
                  "key-1",
                  "PR1",
                  java.time.LocalDate.parse("2026-04-03"),
                  SECRET_WORD,
                  "東京都",
                  "0312345678",
                  "贈り主",
                  ""))
          .value();

      var anonymous = new WebClient(app.port());
      assertThat(locationOf(anonymous.get("/orders"))).startsWith("/login");
      assertThat(locationOf(anonymous.get("/customers"))).startsWith("/login");

      var staff = new WebClient(app.port());
      staff.logIn("suzuki", Staff.PASSWORD);
      var list = staff.get("/orders?q=" + enc(SECRET_WORD));
      assertThat(list.statusCode()).isEqualTo(200);
      assertThat(list.body()).contains("O000001").contains("検索 太郎");
      assertThat(list.headers().firstValue("Referrer-Policy")).contains("no-referrer");
      var detail = staff.get("/orders/O000001");
      assertThat(detail.body()).contains(SECRET_WORD).contains("BA001").contains("PR1");
      assertThat(staff.get("/orders/O999999").statusCode()).isEqualTo(404);
      assertThat(staff.get("/orders?deliveryFrom=ちがう").statusCode()).isEqualTo(422);
      assertThat(staff.get("/orders?status=shipped").body()).contains("該当する受注はありません");
      var customerSearch = staff.get("/customers?q=" + enc("検索"));
      assertThat(customerSearch.body()).contains("taro@example.com").contains("使用中");
      assertThat(customerSearch.headers().firstValue("Referrer-Policy")).contains("no-referrer");
    }

    var logs = TestLog.read(directory).text();
    assertThat(logs).doesNotContain(SECRET_WORD);
    assertThat(
            owner
                .sql("SELECT count(*) FROM operation_entry WHERE content LIKE :word")
                .param("word", "%" + SECRET_WORD + "%")
                .query(Integer.class)
                .single())
        .isZero();
  }

  @Test
  @DisplayName("仮のパスワードは、発行の応答の 1 回だけ示し、どの記録にも残らない。得意先は新しいパスワードを決めてから使える")
  void issuesTemporaryPassword() throws IOException {
    var owner = database.asOwner();
    String shown;
    try (var app =
        TestApp.web(
            database.app(),
            new TestClock("2026-04-01T00:15:00Z"),
            "bouquet.log-directory=" + directory)) {
      Fixtures.clearBusinessData(owner);
      owner.sql("DELETE FROM staff_member").update();
      Staff.createSatoWithPassword(app);
      Staff.createWithPassword(app, "suzuki", "鈴木", false);
      app.get(bouquet.accounts.CustomerAccounts.class)
          .register("再発行 花子", "hanako@example.com", new bouquet.shared.Secret("とても長いパスワード 12345"))
          .value();
      var customerId = owner.sql("SELECT customer_id FROM customer").query(String.class).single();
      var staff = new WebClient(app.port());
      staff.logIn("suzuki", Staff.PASSWORD);
      staff.get("/customers?q=" + enc("再発行"));

      var ask = staff.get("/customers/" + customerId + "/temporary-password");
      assertThat(ask.statusCode()).isEqualTo(200);
      assertThat(ask.body()).contains("仮のパスワードを出しますか");
      var stale = staff.post("/customers/" + customerId + "/temporary-password", "version", "9");
      assertThat(stale.statusCode()).isEqualTo(409);
      var issued = staff.post("/customers/" + customerId + "/temporary-password", "version", "1");
      assertThat(issued.statusCode()).isEqualTo(200);
      var matcher = SHOWN.matcher(issued.body());
      assertThat(matcher.find()).isTrue();
      shown = matcher.group(1);
      assertThat(shown).isNotEmpty();
      assertThat(issued.headers().firstValue("Cache-Control")).contains("no-store");
      assertThat(staff.get("/customers/" + customerId + "/temporary-password").body())
          .doesNotContain(shown);

      var customer = new WebClient(app.port());
      customer.get("/shop/login");
      var login = customer.post("/shop/login", "email", "hanako@example.com", "password", shown);
      assertThat(locationOf(login)).startsWith("/shop/password");
      assertThat(
              owner
                  .sql(
                      "SELECT content FROM operation_entry WHERE operation_kind = 'customer.temporary-password-issued'")
                  .query(String.class)
                  .list())
          .hasSize(1)
          .allSatisfy(content -> assertThat(content).doesNotContain(shown));
    }

    assertThat(TestLog.read(directory).text()).doesNotContain(shown);
  }
}
