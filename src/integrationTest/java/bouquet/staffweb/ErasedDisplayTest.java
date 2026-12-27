package bouquet.staffweb;

import static bouquet.testing.WebClient.locationOf;
import static org.assertj.core.api.Assertions.assertThat;

import bouquet.accounts.CustomerAccounts;
import bouquet.ordering.OrderRequest;
import bouquet.ordering.Ordering;
import bouquet.shared.Actor;
import bouquet.shared.Secret;
import bouquet.testing.Fixtures;
import bouquet.testing.Staff;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import bouquet.testing.WebClient;
import java.nio.file.Path;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@Tag("u8")
@DisplayName("消去済みの表示（C4、S6、S7、S9、S11。BR51.1、BR51.2、AC9.2.1、AC9.2.4、NFR11.18）")
class ErasedDisplayTest {
  private static final String ERASED = "個人情報は消去済みです";
  private static final String PASSWORD_TEXT = "とても長いパスワード 12345";
  private static final String RECIPIENT = "届け先 花子";

  @TempDir private Path directory;

  private final TestDatabase database = TestDatabase.migrated();

  private TestApp start() {
    var app =
        TestApp.web(
            database.app(),
            new TestClock("2026-04-01T00:15:00Z"),
            "bouquet.log-directory=" + directory.resolve("logs"),
            "bouquet.ledger.directory=" + directory.resolve("ledger"));
    var owner = database.asOwner();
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
    return app;
  }

  private String customer(TestApp app, String name, String email) {
    app.get(CustomerAccounts.class).register(name, email, new Secret(PASSWORD_TEXT));
    return database
        .asOwner()
        .sql("SELECT customer_id FROM customer WHERE email = :e")
        .param("e", email)
        .query(String.class)
        .single();
  }

  private String order(TestApp app, String customerId, String key) {
    return app.get(Ordering.class)
        .confirmOrder(
            Actor.customer(customerId),
            new OrderRequest(
                key,
                "PR1",
                LocalDate.parse("2026-04-06"),
                RECIPIENT,
                "東京都 1-1",
                "0312345678",
                "贈り主 太郎",
                "おめでとう"))
        .value()
        .order()
        .orderNumber();
  }

  /** 期限の消去と同じ形（V5 の CHECK を満たす）に、受注 1 件の個人情報を消す。 */
  private void eraseOrder(String number) {
    database
        .asOwner()
        .sql(
            "UPDATE shop_order SET anonymized_at = now(), recipient_name = NULL,"
                + " recipient_address = NULL, recipient_phone = NULL, sender_name = NULL,"
                + " message = NULL WHERE order_number = :n")
        .param("n", number)
        .update();
  }

  @Test
  @DisplayName("消した受注は、S6 の内容と一覧、S7 の出荷の区切り、C4 に、同じ言葉で出る。元の文字はどこにもない")
  void showsErasedOrdersEverywhere() {
    try (var app = start()) {
      var id = customer(app, "表示 花子", "show@example.com");
      var number = order(app, id, "show-1");
      var other = order(app, id, "show-2");
      database
          .asOwner()
          .sql("UPDATE shop_order SET status = 'bundled' WHERE order_number = :n")
          .param("n", number)
          .update();
      var shop = new WebClient(app.port());
      shop.get("/shop/login");
      shop.post("/shop/login", "email", "show@example.com", "password", PASSWORD_TEXT);
      eraseOrder(number);

      var c4 = shop.get("/shop/orders/" + number);
      assertThat(c4.statusCode()).isEqualTo(200);
      assertThat(c4.body()).contains(ERASED).contains(number).contains("花束");
      assertThat(c4.body())
          .doesNotContain(RECIPIENT)
          .doesNotContain("東京都 1-1")
          .doesNotContain("おめでとう");
      assertThat(shop.get("/shop/orders/" + other).body())
          .contains(RECIPIENT)
          .doesNotContain(ERASED);

      var staff = new WebClient(app.port());
      staff.logIn("suzuki", Staff.PASSWORD);
      var s6 = staff.get("/orders/" + number);
      assertThat(s6.body()).contains(ERASED).contains("花束").contains("受注");
      assertThat(s6.body()).doesNotContain(RECIPIENT).doesNotContain("おめでとう");
      assertThat(staff.get("/orders/" + other).body()).contains(RECIPIENT).doesNotContain(ERASED);

      var s7 = staff.get("/bundling/shipping?shipDate=2026-04-05");
      assertThat(s7.statusCode()).isEqualTo(200);
      assertThat(s7.body()).contains(number).contains(ERASED).doesNotContain(RECIPIENT);

      var list = staff.get("/orders");
      assertThat(list.body()).contains(number).contains(other).doesNotContain(RECIPIENT);
    }
  }

  @Test
  @DisplayName("消去済みの得意先は、氏名とメールアドレスの代わりに「消去済み」。消去と仮のパスワードの操作を出さず、氏名では見つからない")
  void showsErasedCustomerOnS9() {
    try (var app = start()) {
      var id = customer(app, "消える 花子", "gone@example.com");
      var staff = new WebClient(app.port());
      staff.logIn("suzuki", Staff.PASSWORD);
      var version =
          database
              .asOwner()
              .sql("SELECT version FROM customer WHERE customer_id = :id")
              .param("id", id)
              .query(Integer.class)
              .single();
      staff.get("/customers");
      var done = staff.post("/customers/" + id + "/erasure", "version", String.valueOf(version));
      assertThat(locationOf(done)).isEqualTo("/customers?erasure=completed");

      var search =
          staff.get(
              "/customers?q="
                  + java.net.URLEncoder.encode("消える", java.nio.charset.StandardCharsets.UTF_8));
      assertThat(search.body()).contains("見つかりませんでした。").doesNotContain("消える 花子");

      assertThat(staff.get("/customers/" + id + "/erasure").statusCode()).isEqualTo(409);
      assertThat(staff.get("/customers/" + id + "/temporary-password").statusCode()).isEqualTo(409);
    }
  }
}
