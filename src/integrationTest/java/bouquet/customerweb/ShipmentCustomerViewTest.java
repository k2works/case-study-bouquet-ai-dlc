package bouquet.customerweb;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.ordering.BundlingTarget;
import bouquet.ordering.Ordering;
import bouquet.shared.Actor;
import bouquet.testing.Fixtures;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import bouquet.testing.WebClient;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u7")
@DisplayName("結束と出荷の、得意先への見え方（BR41.2、AC5.3.2、NFR3.43）")
class ShipmentCustomerViewTest {
  private static final String PASSWORD = "とても長いパスワード 12345";
  private static final Pattern KEY =
      Pattern.compile("name=\"submissionKey\"[^>]*value=\"([^\"]+)\"");
  private static final Actor STAFF = Actor.staff("sato", false);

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

  private static String[] order(String key) {
    return new String[] {
      "submissionKey", key,
      "productCode", "PR1",
      "deliveryDate", "2026-04-03",
      "recipientName", "届け先 太郎",
      "recipientAddress", "東京都千代田区 1-1",
      "recipientPhone", "03-1234-5678",
      "senderName", "贈り主 花子",
      "message", "おめでとう"
    };
  }

  @Test
  @DisplayName("出荷済みは「出荷済み」と見え、結束した日、担当者、在庫、入荷分、単品は、一覧にも詳細にも出ない")
  void customerSeesShippedWithoutStaffOrStockDetails() {
    var owner = database.asOwner();
    Fixtures.clearBusinessData(owner);
    owner.sql("DELETE FROM staff_member").update();
    clock.set("2026-04-01T00:15:00Z");
    Fixtures.item(owner, "BA001", 5);
    owner
        .sql(
            "INSERT INTO stock_lot (lot_id, item_code, arrival_date, expiry_date,"
                + " received_quantity, remaining_quantity, origin, purchase_number)"
                + " VALUES ('LOT-VIEW', 'BA001', '2026-04-01', '2026-04-06', 10, 10, 'initial',"
                + " NULL)")
        .update();
    Fixtures.product(owner, "PR1", "BA001");
    Fixtures.staff(owner, "sato", "佐藤 結束係", false);

    var browser = new WebClient(app.port());
    browser.get("/shop/register");
    browser.post(
        "/shop/register", "name", "山田 花子", "email", "view@example.com", "password", PASSWORD);
    browser.get("/shop/products");
    var review = browser.post("/shop/order/review", withoutKey(order("")));
    var matcher = KEY.matcher(review.body());
    assertThat(matcher.find()).isTrue();
    browser.post("/shop/order", order(matcher.group(1)));

    // 出荷日（4 月 2 日）に、社内の担当者が結束して出荷する。
    clock.set("2026-04-02T00:15:00Z");
    var ordering = app.get(Ordering.class);
    var version =
        owner
            .sql("SELECT version FROM shop_order WHERE order_number = 'O000001'")
            .query(Integer.class)
            .single();
    var bundled =
        ordering.bundleOrders(STAFF, List.of(new BundlingTarget("O000001", version))).value();
    var customer = new WebClient(app.port());
    customer.get("/shop/login");
    customer.post("/shop/login", "email", "view@example.com", "password", PASSWORD);
    var whenBundled = customer.get("/shop/orders/O000001");
    assertThat(whenBundled.statusCode()).isEqualTo(200);
    assertThat(whenBundled.body()).contains("結束済み");

    ordering.shipOrders(
        STAFF, List.of(new BundlingTarget("O000001", bundled.getFirst().version())));
    var detail = customer.get("/shop/orders/O000001");
    var history = customer.get("/shop/orders");

    assertThat(detail.statusCode()).isEqualTo(200);
    assertThat(detail.body()).contains("出荷済み").contains("O000001");
    assertThat(history.body()).contains("O000001").contains("出荷済み");
    for (var body : List.of(whenBundled.body(), detail.body(), history.body())) {
      assertThat(body)
          .doesNotContain("sato")
          .doesNotContain("佐藤")
          .doesNotContain("LOT-VIEW")
          .doesNotContain("BA001")
          .doesNotContain("bundledOn")
          .doesNotContain("shippedOn")
          .doesNotContain("shippedBy")
          .doesNotContain("order.shipped")
          .doesNotContain("order.bundled");
    }
  }

  private static String[] withoutKey(String[] fields) {
    return java.util.Arrays.copyOfRange(fields, 2, fields.length);
  }
}
