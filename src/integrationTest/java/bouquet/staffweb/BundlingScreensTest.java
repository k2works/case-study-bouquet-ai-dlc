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

@Tag("u7")
@DisplayName("結束と出荷の画面（S7。AC7.1.1 から AC7.4.3、NFR3.39、NFR3.42）")
class BundlingScreensTest {
  private static final String SECRET_WORD = "ひみつの届け先";
  private static final String SHIP_DAY = "2026-04-02";

  @TempDir private Path directory;

  private final TestDatabase database = TestDatabase.migrated();
  private final TestClock clock = new TestClock("2026-04-01T00:15:00Z");

  private TestApp start(int stock) {
    var app = TestApp.web(database.app(), clock, "bouquet.log-directory=" + directory);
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
                + " VALUES ('L1', 'BA001', '2026-04-01', '2026-04-06', :n, :n, 'initial', NULL)")
        .param("n", stock)
        .update();
    Fixtures.product(owner, "PR1", "BA001");
    return app;
  }

  private String order(TestApp app, String key) {
    var customers = app.get(bouquet.accounts.CustomerAccounts.class);
    customers.register("結束 太郎", key + "@example.com", new Secret("とても長いパスワード 12345"));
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
                LocalDate.parse("2026-04-03"),
                SECRET_WORD,
                "東京都千代田区",
                "0312345678",
                "贈り主",
                "おめでとう"))
        .value()
        .order()
        .orderNumber();
  }

  @Test
  @DisplayName("結束指示を開き、確かめを通して結束する。成功は 303 で戻り、二重の送信は版で止まり、足りない受注は理由つきで断る")
  void instructionAndBundle() throws IOException {
    try (var app = start(2)) {
      var first = order(app, "a");
      var second = order(app, "b");
      database.asOwner().sql("UPDATE stock_lot SET remaining_quantity = 1").update();
      clock.set("2026-04-02T00:15:00Z");
      var staff = new WebClient(app.port());
      staff.logIn("suzuki", Staff.PASSWORD);
      staff.get("/bundling");

      var page = staff.get("/bundling?shipDate=" + SHIP_DAY);
      assertThat(page.statusCode()).isEqualTo(200);
      assertThat(page.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
      assertThat(page.headers().firstValue("Referrer-Policy").orElse("")).isEqualTo("no-referrer");
      assertThat(page.body()).contains(first).contains(second).contains("花束 PR1");

      var asked = staff.post("/bundling/bundle", "shipDate", SHIP_DAY, "target", first + ":1");
      assertThat(asked.statusCode()).isEqualTo(200);
      assertThat(asked.body()).contains(first);

      var lacking =
          staff.post(
              "/bundling/bundle",
              "shipDate",
              SHIP_DAY,
              "confirmed",
              "true",
              "target",
              first + ":1",
              "target",
              second + ":1");
      assertThat(lacking.statusCode()).isEqualTo(422);
      assertThat(lacking.body()).contains("BA001").contains("1 本足りません");
      assertThat(lacking.body()).contains("/items/BA001/lots").contains("在庫数を直す");
      assertThat(page.body()).contains("/bundling/could-not-ship/" + second);

      var done =
          staff.post(
              "/bundling/bundle",
              "shipDate",
              SHIP_DAY,
              "confirmed",
              "true",
              "target",
              first + ":1");
      assertThat(done.statusCode()).isEqualTo(303);
      assertThat(locationOf(done)).isEqualTo("/bundling?shipDate=" + SHIP_DAY + "&bundledCount=1");
      assertThat(staff.get(locationOf(done)).body()).contains("1 件を結束済みにしました。");

      var again =
          staff.post(
              "/bundling/bundle",
              "shipDate",
              SHIP_DAY,
              "confirmed",
              "true",
              "target",
              first + ":1");
      assertThat(again.statusCode()).isIn(409, 422);

      var broken =
          staff.post(
              "/bundling/bundle", "shipDate", SHIP_DAY, "confirmed", "true", "target", "でたらめ");
      assertThat(broken.statusCode()).isEqualTo(422);
      assertThat(
              staff
                  .postWithoutCsrf(
                      "/bundling/bundle",
                      "shipDate",
                      SHIP_DAY,
                      "confirmed",
                      "true",
                      "target",
                      second + ":1")
                  .statusCode())
          .isIn(401, 403);
    }
  }

  @Test
  @DisplayName("今日以外の指示は、結束のボタンを出さない。形の悪い日付は今日として扱う。0 件でも開ける")
  void otherDaysAndEmpty() throws IOException {
    try (var app = start(10)) {
      order(app, "c");
      var staff = new WebClient(app.port());
      staff.logIn("suzuki", Staff.PASSWORD);
      staff.get("/bundling");

      var other = staff.get("/bundling?shipDate=2026-04-20");
      assertThat(other.statusCode()).isEqualTo(200);
      assertThat(other.body()).doesNotContain("選んだ受注を結束する");
      assertThat(staff.get("/bundling?shipDate=でたらめ").statusCode()).isEqualTo(200);
      assertThat(staff.get("/bundling/shipping?shipDate=2026-04-20").statusCode()).isEqualTo(200);
    }
  }

  @Test
  @DisplayName("出荷日を過ぎた受付済みは、結束のボタンを出さず、「出荷できずにする」と受注へのリンクを示す")
  void overdueOrdersOfferCouldNotShip() throws IOException {
    try (var app = start(10)) {
      var number = order(app, "i");
      clock.set("2026-04-03T00:15:00Z");
      var staff = new WebClient(app.port());
      staff.logIn("suzuki", Staff.PASSWORD);
      staff.get("/bundling");

      var page = staff.get("/bundling?shipDate=" + SHIP_DAY);

      assertThat(page.statusCode()).isEqualTo(200);
      assertThat(page.body())
          .contains("出荷日を過ぎた受付済みの受注")
          .contains("/bundling/could-not-ship/" + number)
          .contains("/orders/" + number)
          .doesNotContain("選んだ受注を結束する");
    }
  }

  @Test
  @DisplayName("出荷: 結束済みを届け先つきで示し、出荷済みにする。受付済みは「先に結束してください」で断る")
  void shipping() throws IOException {
    try (var app = start(10)) {
      var bundled = order(app, "d");
      var accepted = order(app, "e");
      clock.set("2026-04-02T00:15:00Z");
      var staff = new WebClient(app.port());
      staff.logIn("suzuki", Staff.PASSWORD);
      staff.get("/bundling");
      var bundling =
          staff.post(
              "/bundling/bundle",
              "shipDate",
              SHIP_DAY,
              "confirmed",
              "true",
              "target",
              bundled + ":1");
      assertThat(bundling.statusCode()).as(bundling.body()).isEqualTo(303);

      var page = staff.get("/bundling/shipping?shipDate=" + SHIP_DAY);
      assertThat(page.statusCode()).isEqualTo(200);
      assertThat(page.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
      assertThat(page.headers().firstValue("Referrer-Policy").orElse("")).isEqualTo("no-referrer");
      assertThat(page.body())
          .contains(bundled)
          .contains(SECRET_WORD)
          .contains("東京都千代田区")
          .contains("0312345678")
          .contains("おめでとう")
          .doesNotContain(accepted);

      var tooEarly = staff.post("/bundling/ship", "shipDate", SHIP_DAY, "target", accepted + ":1");
      assertThat(tooEarly.statusCode()).isEqualTo(422);
      assertThat(tooEarly.body()).contains("先に結束してください。");
      assertThat(staff.post("/bundling/ship", "shipDate", SHIP_DAY).statusCode()).isEqualTo(422);

      var shipped = staff.post("/bundling/ship", "shipDate", SHIP_DAY, "target", bundled + ":2");
      assertThat(shipped.statusCode()).isEqualTo(303);
      assertThat(locationOf(shipped))
          .isEqualTo("/bundling/shipping?shipDate=" + SHIP_DAY + "&shippedCount=1");
      assertThat(staff.get(locationOf(shipped)).body()).contains("1 件を出荷済みにしました。");
      assertThat(
              staff
                  .post("/bundling/ship", "shipDate", SHIP_DAY, "target", bundled + ":2")
                  .statusCode())
          .isEqualTo(409);
    }
    var log = TestLog.read(directory);
    var completed = log.last("order.bundle-completed");
    assertThat(completed.get("orderCount").asInt()).isEqualTo(1);
    assertThat(completed.get("allocatedOrderCount").asInt()).isEqualTo(2);
    assertThat(completed.get("lockedItemCount").asInt()).isEqualTo(1);
    assertThat(completed.has("laneWaitMillis")).isTrue();
    assertThat(completed.has("waitMillis")).isTrue();
    assertThat(completed.has("txMillis")).isTrue();
    assertThat(log.last("order.ship-completed").get("orderCount").asInt()).isEqualTo(1);
    assertThat(log.events("order.bundle-rejected"))
        .anySatisfy(event -> {
          assertThat(event.get("operation").asString()).isEqualTo("ship");
          assertThat(event.get("reason").asString()).isEqualTo("transition-not-allowed");
        });
    assertThat(log.text())
        .doesNotContain(SECRET_WORD)
        .doesNotContain("0312345678")
        .doesNotContain("東京都千代田区")
        .doesNotContain("おめでとう");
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
  @DisplayName("出荷できず: 確かめの画面、確定、月ごとの件数と月の一覧。結束済みと明日以降の受注は理由を示して断る")
  void couldNotShip() throws IOException {
    try (var app = start(10)) {
      var number = order(app, "f");
      var bundled = order(app, "g");
      clock.set("2026-04-02T00:15:00Z");
      var staff = new WebClient(app.port());
      staff.logIn("suzuki", Staff.PASSWORD);
      staff.get("/bundling");
      staff.post(
          "/bundling/bundle", "shipDate", SHIP_DAY, "confirmed", "true", "target", bundled + ":1");

      var ask = staff.get("/bundling/could-not-ship/" + number);
      assertThat(ask.statusCode()).isEqualTo(200);
      assertThat(ask.body()).contains(number).contains("出荷できずにする");
      var refused = staff.get("/bundling/could-not-ship/" + bundled);
      assertThat(refused.statusCode()).isEqualTo(422);
      assertThat(refused.body()).contains("出荷できずにできません");
      assertThat(staff.get("/bundling/could-not-ship/NONE").statusCode()).isEqualTo(404);

      var done = staff.post("/bundling/could-not-ship/" + number, "version", "1");
      assertThat(done.statusCode()).isEqualTo(303);
      assertThat(locationOf(done)).isEqualTo("/bundling?couldNotShipped=true");
      assertThat(staff.get(locationOf(done)).body()).contains("得意先への連絡が必要です");
      assertThat(staff.post("/bundling/could-not-ship/" + number, "version", "1").statusCode())
          .isEqualTo(409);

      var counts = staff.get("/bundling/could-not-ship-counts");
      assertThat(counts.statusCode()).isEqualTo(200);
      assertThat(counts.body()).contains("2026-04");
      assertThat(staff.get("/bundling/could-not-ship-counts?fromMonth=2026-13").statusCode())
          .isEqualTo(422);
      assertThat(staff.get("/bundling/could-not-ship-counts?fromMonth=ab").statusCode())
          .isEqualTo(422);
      var month = staff.get("/bundling/could-not-ship-counts/2026-04");
      assertThat(month.statusCode()).isEqualTo(200);
      assertThat(month.body()).contains(number);
      assertThat(staff.get("/bundling/could-not-ship-counts/でたらめ").statusCode()).isEqualTo(404);
    }
    var log = TestLog.read(directory);
    assertThat(log.events("order.could-not-ship-completed")).hasSize(1);
    assertThat(log.events("order.could-not-ship-counted")).isNotEmpty();
    assertThat(log.text()).doesNotContain(SECRET_WORD).doesNotContain("0312345678");
  }

  @Test
  @DisplayName("単品の押さえが待ちきれないとき、「混み合っています」を 503 で示し、休止の画面にはならず、何も変わらない")
  void busyIsShownInTheStaffFrame() throws Exception {
    try (var app = start(10)) {
      var number = order(app, "h");
      clock.set("2026-04-02T00:15:00Z");
      var staff = new WebClient(app.port());
      staff.logIn("suzuki", Staff.PASSWORD);
      staff.get("/bundling");
      var owner = database.owner();
      try (var holder =
          java.sql.DriverManager.getConnection(
              database.url(), owner.username(), owner.password())) {
        holder.setAutoCommit(false);
        try (var statement = holder.createStatement()) {
          statement.execute("SELECT 1 FROM item WHERE item_code = 'BA001' FOR UPDATE");
          var busy =
              staff.post(
                  "/bundling/bundle",
                  "shipDate",
                  SHIP_DAY,
                  "confirmed",
                  "true",
                  "target",
                  number + ":1");

          assertThat(busy.statusCode()).isEqualTo(503);
          assertThat(busy.body()).contains("混み合っています。もう一度お試しください。");
          assertThat(busy.body()).doesNotContain("ただいま休止");
          assertThat(busy.body()).contains(SHIP_DAY);
          holder.rollback();
        }
      }
      assertThat(
              database
                  .asOwner()
                  .sql("SELECT status FROM shop_order WHERE order_number = :n")
                  .param("n", number)
                  .query(String.class)
                  .single())
          .isEqualTo("accepted");
    }
  }

  @Test
  @DisplayName("8 時間操作がなければ、結束の確定の送信はログインの画面へ戻し、選んだ内容も次の行き先も残さず、何も変えない（AC7.2.1）")
  void expiredBundleSubmissionGoesToLogin() throws IOException {
    try (var app = start(10)) {
      var number = order(app, "expired");
      clock.set(SHIP_DAY + "T00:15:00Z");
      var staff = new WebClient(app.port());
      staff.logIn(Staff.SATO, Staff.PASSWORD);
      staff.get("/bundling");
      clock.advance(java.time.Duration.ofHours(8));

      var response =
          staff.post(
              "/bundling/bundle",
              "shipDate",
              SHIP_DAY,
              "confirmed",
              "true",
              "target",
              number + ":1");

      assertThat(locationOf(response)).isEqualTo("/login?reason=session-expired");
      assertThat(locationOf(response)).doesNotContain("next").doesNotContain(number);
      assertThat(staff.get(locationOf(response)).body()).doesNotContain(number);
      assertThat(
              database
                  .asOwner()
                  .sql("SELECT status FROM shop_order WHERE order_number = :n")
                  .param("n", number)
                  .query(String.class)
                  .single())
          .isEqualTo("accepted");
    }
  }

  @Test
  @DisplayName("得意先の ID とログインなしでは、どの画面も開けない")
  void staffOnly() throws IOException {
    try (var app = start(10)) {
      var anonymous = new WebClient(app.port());
      for (var path :
          new String[] {
            "/bundling",
            "/bundling/shipping",
            "/bundling/could-not-ship-counts",
            "/bundling/could-not-ship/X"
          }) {
        var response = anonymous.get(path);
        assertThat(response.statusCode()).isIn(302, 303, 401, 403);
        assertThat(response.body()).doesNotContain(SECRET_WORD);
      }
    }
  }
}
