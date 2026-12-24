package bouquet.shared.logging;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.testing.Fixtures;
import bouquet.testing.Staff;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import bouquet.testing.TestLog;
import bouquet.testing.WebClient;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@Tag("u5")
@DisplayName("記録に出さないものの通しテストと、出来事の欄（BR31.9、NFR4.11、NFR10.16 から NFR10.21）")
class PrivacyLogTest {
  private static final String NAME = "秘密の氏名テスト";
  private static final String EMAIL = "himitsu-mail@example.com";
  private static final String PASSWORD = "ひみつの 合言葉 テスト 2026";
  private static final String WRONG = "まちがいの 合言葉 テスト 2026";
  private static final String RECIPIENT = "秘密の届け先テスト";
  private static final String ADDRESS = "秘密の住所テスト丁目";
  private static final String SENDER = "秘密の贈り主テスト";
  private static final String MESSAGE = "秘密のメッセージテスト";
  private static final String SEARCH = "秘密の検索語テスト";
  private static final Pattern KEY =
      Pattern.compile("name=\"submissionKey\"[^>]*value=\"([^\"]+)\"");

  /** 出来事ごとに許す欄の名前。出来事の欄を増やすときは、ここに足す。 */
  private static final Set<String> COMMON =
      Set.of("time", "level", "message", "logger", "event", "error", "requestId");

  @TempDir private Path directory;

  private final TestDatabase database = TestDatabase.migrated();

  private static String enc(String value) {
    return URLEncoder.encode(value, StandardCharsets.UTF_8);
  }

  @Test
  @DisplayName("登録、ログイン、失敗、締め出し、確定、重ねての送信、履歴、検索、仮のパスワードを通しても、値はどの記録にも出ない")
  void keepsValuesOutOfEveryPlace() throws IOException {
    var owner = database.asOwner();
    String temporary;
    try (var app =
        TestApp.web(
            database.app(),
            new TestClock("2026-04-01T00:15:00Z"),
            "bouquet.log-directory=" + directory)) {
      Fixtures.clearBusinessData(owner);
      owner.sql("DELETE FROM staff_member").update();
      Staff.createSatoWithPassword(app);
      Fixtures.item(owner, "BA001", 5);
      owner
          .sql(
              "INSERT INTO stock_lot (lot_id, item_code, arrival_date, expiry_date, received_quantity,"
                  + " remaining_quantity, origin, purchase_number) VALUES ('L1', 'BA001',"
                  + " '2026-04-01', '2026-04-06', 10, 10, 'initial', NULL)")
          .update();
      Fixtures.product(owner, "PR1", "BA001");

      // 登録、ログインの失敗、締め出し。
      var shopper = new WebClient(app.port());
      shopper.get("/shop/register");
      shopper.post("/shop/register", "name", NAME, "email", EMAIL, "password", PASSWORD);
      shopper.get("/shop/products");
      var stranger = new WebClient(app.port());
      stranger.get("/shop/login");
      stranger.post("/shop/login", "email", "nobody-" + EMAIL, "password", WRONG);
      for (var i = 0; i < 6; i++) {
        stranger.get("/shop/login");
        stranger.post("/shop/login", "email", EMAIL, "password", WRONG);
      }

      // 確定、重ねての送信、断り。
      var review =
          shopper.post(
              "/shop/order/review",
              "productCode",
              "PR1",
              "deliveryDate",
              "2026-04-03",
              "recipientName",
              RECIPIENT,
              "recipientAddress",
              ADDRESS,
              "recipientPhone",
              "03-1234-5678",
              "senderName",
              SENDER,
              "message",
              MESSAGE);
      var matcher = KEY.matcher(review.body());
      assertThat(matcher.find()).isTrue();
      var key = matcher.group(1);
      var fields =
          new String[] {
            "submissionKey",
            key,
            "productCode",
            "PR1",
            "deliveryDate",
            "2026-04-03",
            "recipientName",
            RECIPIENT,
            "recipientAddress",
            ADDRESS,
            "recipientPhone",
            "03-1234-5678",
            "senderName",
            SENDER,
            "message",
            MESSAGE
          };
      shopper.get("/shop/order");
      var placed = shopper.post("/shop/order", fields);
      assertThat(placed.statusCode()).isEqualTo(303);
      shopper.get("/shop/order");
      shopper.post("/shop/order", fields);
      shopper.get("/shop/order");
      shopper.post(
          "/shop/order",
          "submissionKey",
          "key-other",
          "productCode",
          "PR1",
          "deliveryDate",
          "2026-01-01",
          "recipientName",
          RECIPIENT,
          "recipientAddress",
          ADDRESS,
          "recipientPhone",
          "x",
          "senderName",
          SENDER,
          "message",
          MESSAGE);
      shopper.get("/shop/orders");
      shopper.get("/shop/orders/O000001");
      shopper.get("/shop/orders/O000099");

      // 社内の検索と仮のパスワード。
      var staff = new WebClient(app.port());
      staff.logIn(Staff.SATO, Staff.PASSWORD);
      staff.get("/orders?q=" + enc(SEARCH));
      staff.get("/orders?q=" + enc(RECIPIENT));
      staff.get("/customers?q=" + enc(NAME));
      var customerId = owner.sql("SELECT customer_id FROM customer").query(String.class).single();
      staff.get("/customers/" + customerId + "/temporary-password");
      var issued = staff.post("/customers/" + customerId + "/temporary-password", "version", "1");
      var found =
          Pattern.compile("data-testid=\"temporary-password\">([^<]+)<").matcher(issued.body());
      assertThat(found.find()).isTrue();
      temporary = found.group(1);
    }

    var log = TestLog.read(directory);
    var operations =
        String.join(
            "\n",
            owner
                .sql(
                    "SELECT coalesce(content, '') || ' ' || coalesce(target_id, '') || ' ' ||"
                        + " coalesce(operation_kind, '') FROM operation_entry")
                .query(String.class)
                .list());
    for (var secret :
        List.of(
            NAME,
            EMAIL,
            PASSWORD,
            WRONG,
            RECIPIENT,
            ADDRESS,
            SENDER,
            MESSAGE,
            SEARCH,
            temporary,
            "03-1234-5678",
            "0312345678")) {
      assertThat(log.text()).as("動作の記録: " + secret).doesNotContain(secret);
      assertThat(log.text()).as("動作の記録（符号化）: " + secret).doesNotContain(enc(secret));
      assertThat(operations).as("操作の記録: " + secret).doesNotContain(secret);
    }

    // 出来事が残っている。
    var events = new TreeSet<String>();
    log.events("").forEach(event -> events.add(event.get("event").asString()));
    assertThat(events)
        .contains(
            "order.confirmed",
            "order.duplicate-submission",
            "order.rejected",
            "customer.registered",
            "customer.login-failed",
            "customer.account-locked",
            "passwords.verified");

    // 欄の許す一覧: 出来事ごとに、使ってよい欄だけが出る。
    var allowed =
        java.util.Map.of(
            "order.confirmed", Set.of("millis", "waitMillis", "txMillis", "orderNumber"),
            "order.duplicate-submission", Set.of("orderNumber", "customerId"),
            "order.rejected", Set.of("customerId", "reason", "cause", "waited"),
            "customer.registered", Set.of("customerId"),
            "customer.login-failed", Set.of("kind", "customerId"),
            "customer.account-locked", Set.of("kind", "customerId"),
            "passwords.verified", Set.of("kind", "millis", "waitMillis"));
    allowed.forEach((event, fields) ->
        log.events(event).stream()
            .filter(line -> line.get("event").asString().equals(event))
            .forEach(line -> {
              var names = new TreeSet<String>();
              line.propertyNames().forEach(names::add);
              names.removeAll(COMMON);
              // 要求の番号などの共通の欄（MDC）は、event の外で許す。
              names.removeIf(name ->
                  name.equals("operation")
                      || name.equals("requestNumber")
                      || name.equals("request")
                      || name.equals("operationNumber"));
              assertThat(names).as(event).isSubsetOf(fields);
            }));
  }
}
