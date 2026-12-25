package bouquet.staffweb;

import static bouquet.testing.WebClient.locationOf;
import static org.assertj.core.api.Assertions.assertThat;

import bouquet.ordering.OrderRequest;
import bouquet.ordering.Ordering;
import bouquet.shared.Actor;
import bouquet.shared.Secret;
import bouquet.testing.Fixtures;
import bouquet.testing.Staff;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import bouquet.testing.TestLog;
import bouquet.testing.WebClient;
import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@Tag("u6")
@DisplayName("受注の画面の届け日の変更と取り消し（S6、BR36.2 から BR38.2、BR39.2、NFR3.31 から NFR3.33）")
class OrderChangeScreensTest {
  private static final String SECRET_WORD = "ひみつの届け先";

  @TempDir private Path directory;

  private final TestDatabase database = TestDatabase.migrated();

  private static TestApp start(TestDatabase database, Path directory) {
    var app =
        TestApp.web(
            database.app(),
            new TestClock("2026-04-01T00:15:00Z"),
            "bouquet.log-directory=" + directory);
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

  private static String order(TestApp app, TestDatabase database, String key) {
    var customers = app.get(bouquet.accounts.CustomerAccounts.class);
    customers.register("変更 太郎", key + "@example.com", new Secret("とても長いパスワード 12345"));
    var customerId =
        database
            .asOwner()
            .sql("SELECT customer_id FROM customer WHERE email = :e")
            .param("e", key + "@example.com")
            .query(String.class)
            .single();
    return app.get(Ordering.class)
        .confirmOrder(
            Actor.customer(customerId),
            new OrderRequest(
                key,
                "PR1",
                LocalDate.parse("2026-04-06"),
                SECRET_WORD,
                "東京都",
                "0312345678",
                "贈り主",
                ""))
        .value()
        .order()
        .orderNumber();
  }

  @Test
  @DisplayName("確かめ、変更、履歴、取り消しの流れ。変更も取り消しも、303 で受注の画面へ進み、読み直しても二重に送らない")
  void changesAndCancels() throws IOException {
    try (var app = start(database, directory)) {
      var number = order(app, database, "flow");
      var staff = new WebClient(app.port());
      staff.logIn("suzuki", Staff.PASSWORD);

      var detail = staff.get("/orders/" + number);
      assertThat(detail.statusCode()).isEqualTo(200);
      assertThat(detail.body()).contains("変更はありません。").contains("変えられるか調べる");

      var check = staff.get("/orders/" + number + "?newDate=2026-04-04");
      assertThat(check.statusCode()).isEqualTo(200);
      assertThat(check.body()).contains("に変更できます。").contains("届け日を変更する");
      assertThat(staff.get("/orders/" + number).body()).contains("4月6日（月）");

      var changed =
          staff.post("/orders/" + number + "/delivery", "newDate", "2026-04-04", "version", "1");
      assertThat(changed.statusCode()).isEqualTo(303);
      assertThat(locationOf(changed)).isEqualTo("/orders/" + number + "?changed=true");
      var after = staff.get(locationOf(changed));
      assertThat(after.body()).contains("の届け日を").contains("に変更しました。").contains("suzuki");
      var again =
          staff.post("/orders/" + number + "/delivery", "newDate", "2026-04-05", "version", "1");
      assertThat(again.statusCode()).isEqualTo(409);
      assertThat(again.body()).contains("先に変わっています");

      var cancelAsk = staff.get("/orders/" + number + "/cancel");
      assertThat(cancelAsk.statusCode()).isEqualTo(200);
      assertThat(cancelAsk.body()).contains(number).contains("変更 太郎");
      var cancelled = staff.post("/orders/" + number + "/cancel", "version", "2");
      assertThat(cancelled.statusCode()).isEqualTo(303);
      assertThat(staff.get(locationOf(cancelled)).body()).contains("を取り消しました。");
      var twice = staff.post("/orders/" + number + "/cancel", "version", "3");
      assertThat(twice.statusCode()).isEqualTo(422);
      assertThat(staff.get("/orders/" + number).body()).contains("届け日の変更も取り消しもできません");
      assertThat(staff.get("/orders/" + number + "/cancel").statusCode()).isEqualTo(422);
    }
    assertThat(TestLog.read(directory).text()).doesNotContain(SECRET_WORD);
    assertThat(
            database
                .asOwner()
                .sql("SELECT count(*) FROM operation_entry WHERE content LIKE :w")
                .param("w", "%" + SECRET_WORD + "%")
                .query(Integer.class)
                .single())
        .isZero();
  }

  @Test
  @DisplayName("確かめ: 範囲の外、同じ日、実在しない日付、材料の足りない日は、それぞれの案内を示し、何も変えない")
  void showsEachOutcome() throws IOException {
    try (var app = start(database, directory)) {
      var number = order(app, database, "outcomes");
      database.asOwner().sql("UPDATE stock_lot SET remaining_quantity = 0").update();
      var staff = new WebClient(app.port());
      staff.logIn("suzuki", Staff.PASSWORD);

      assertThat(staff.get("/orders/" + number + "?newDate=2026-04-02").body())
          .contains("お届け日は 4月3日 から 6月30日 の間で選んでください。");
      assertThat(staff.get("/orders/" + number + "?newDate=2026-04-06").body())
          .contains("今の届け日と同じです。");
      var invalid = staff.get("/orders/" + number + "?newDate=2026-02-30");
      assertThat(invalid.statusCode()).isEqualTo(422);
      assertThat(invalid.body()).contains("の形で入れてください");
      var short1 = staff.get("/orders/" + number + "?newDate=2026-04-03");
      assertThat(short1.body()).contains("材料が間に合わず").contains("data-testid=\"near-dates\"");
      assertThat(short1.body()).doesNotContain("届け日を変更する");
      var refused =
          staff.post("/orders/" + number + "/delivery", "newDate", "2026-04-03", "version", "1");
      assertThat(refused.statusCode()).isEqualTo(422);
      assertThat(
              database
                  .asOwner()
                  .sql("SELECT delivery_date::text FROM shop_order")
                  .query(String.class)
                  .single())
          .isEqualTo("2026-04-06");
    }
  }

  @Test
  @DisplayName("ログインなしと得意先は変更と取り消しの入口を使えず、履歴を読めなければ、その部分だけに案内を示す")
  void guardsAndDegrades() throws IOException {
    try (var app = start(database, directory)) {
      var number = order(app, database, "guards");
      var anonymous = new WebClient(app.port());
      assertThat(locationOf(anonymous.post("/orders/" + number + "/delivery", "version", "1")))
          .startsWith("/login");
      assertThat(locationOf(anonymous.get("/orders/" + number + "/cancel"))).startsWith("/login");

      var staff = new WebClient(app.port());
      staff.logIn("suzuki", Staff.PASSWORD);
      database.asOwner().sql("ALTER TABLE order_delivery_change RENAME TO odc_away").update();
      try {
        var detail = staff.get("/orders/" + number);
        assertThat(detail.statusCode()).isEqualTo(200);
        assertThat(detail.body()).contains("履歴を読めませんでした。").contains(number);
      } finally {
        database.asOwner().sql("ALTER TABLE odc_away RENAME TO order_delivery_change").update();
      }
      assertThat(
              staff
                  .post("/orders/O999999/delivery", "newDate", "2026-04-04", "version", "1")
                  .statusCode())
          .isEqualTo(404);
    }
  }
}
