package bouquet.staffweb;

import static bouquet.testing.WebClient.locationOf;
import static org.assertj.core.api.Assertions.assertThat;

import bouquet.purchasing.NewPurchase;
import bouquet.purchasing.Purchasing;
import bouquet.shared.Actor;
import bouquet.testing.Fixtures;
import bouquet.testing.Staff;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import bouquet.testing.WebClient;
import java.time.LocalDate;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

@Tag("u4")
@DisplayName("発注と入荷の入口（BR27.1、NFR3.16 から NFR3.19、NFR11.7）")
class PurchaseEntryTest {
  private static final String NOW = "2026-04-01T00:15:00Z";
  private static final LocalDate TODAY = LocalDate.of(2026, 4, 1);
  private static final Actor SATO = Actor.staff("sato", true);
  private static final Pattern KEY = Pattern.compile("name=\"key\"[^>]*value=\"([0-9a-f]{32})\"");
  private static final String KEY_A = "0123456789abcdef0123456789abcdef";

  private static JdbcClient owner;
  private static TestApp app;
  private static Purchasing purchasing;

  private WebClient browser;

  @BeforeAll
  static void start() {
    var database = TestDatabase.migrated();
    owner = database.asOwner();
    app = TestApp.web(database.app(), new TestClock(NOW));
    Staff.createSatoWithPassword(app);
    Staff.createWithPassword(app, "suzuki", "鈴木", false);
    purchasing = app.get(Purchasing.class);
  }

  @AfterAll
  static void stop() {
    app.close();
  }

  @BeforeEach
  void open() {
    Fixtures.clearBusinessData(owner);
    Fixtures.item(owner, "BA001", 3);
    purchasing.record(SATO, new NewPurchase("BA001", 100, null, TODAY.plusDays(3), KEY_A)).value();
    browser = new WebClient(app.port());
  }

  private static List<String> screens() {
    return List.of(
        "/purchases",
        "/purchases?item=BA001&date=2026-04-10&quantity=120",
        "/purchases?status=pending",
        "/purchases/preview?item=BA001&required=120&date=2026-04-10",
        "/purchases/P000001/cancel",
        "/purchases/P000001/recorded",
        "/receipts",
        "/purchases/P000001/receive",
        "/purchases/P000001/arrival?date=2026-04-08");
  }

  private static List<String> posts() {
    return List.of(
        "/purchases",
        "/purchases/P000001/cancel",
        "/purchases/P000001/receive",
        "/purchases/P000001/arrival");
  }

  private static int count(String table) {
    return owner.sql("SELECT count(*) FROM " + table).query(Integer.class).single();
  }

  // ---- 入れる人 ----

  @Test
  @DisplayName("ログインしていなければ、どの画面も操作も開かず、ログインを求める（BR27.1）")
  void requiresLogin() {
    for (var path : screens()) {
      assertThat(locationOf(browser.get(path))).as(path).startsWith("/login");
    }
    for (var path : posts()) {
      browser.get("/login");
      assertThat(browser.post(path, "quantity", "1").statusCode()).as(path).isIn(303, 401);
    }
    assertThat(count("purchase_order")).isEqualTo(1);
  }

  @Test
  @DisplayName("得意先の ID では入れず、どの画面も開かない")
  void refusesCustomerId() {
    assertThat(browser.logIn("customer-0001", Staff.PASSWORD).statusCode()).isEqualTo(401);
    for (var path : screens()) {
      assertThat(locationOf(browser.get(path))).as(path).startsWith("/login");
    }
  }

  @Test
  @DisplayName("管理者でない担当者も、すべての画面を開ける")
  void allowsAnyStaffMember() {
    browser.logIn("suzuki", Staff.PASSWORD);

    for (var path : screens()) {
      assertThat(browser.get(path).statusCode()).as(path).isEqualTo(200);
    }
  }

  // ---- 範囲の外と型違い ----

  @Test
  @DisplayName("本数、日付、状態、送信ごとの番号が範囲の外か型違いなら、サーバーでも断り、何も変えない（NFR3.16、NFR3.17、NFR3.19）")
  void rejectsOutOfRangeInput() {
    browser.logIn("suzuki", Staff.PASSWORD);
    browser.get("/purchases");
    var good = "2026-04-10";
    for (var fields :
        List.of(
            new String[] {"item", "BA001", "required", "0", "date", good, "key", key(1)},
            new String[] {"item", "BA001", "required", "abc", "date", good, "key", key(2)},
            new String[] {"item", "BA001", "required", "1.5", "date", good, "key", key(3)},
            new String[] {"item", "BA001", "required", "99999999999", "date", good, "key", key(4)},
            new String[] {
              "item", "BA001", "required", "100", "ordered", "150", "date", good, "key", key(5)
            },
            new String[] {"item", "BA001", "required", "100", "date", "2026-04-02", "key", key(6)},
            new String[] {"item", "BA001", "required", "100", "date", "abc", "key", key(7)},
            new String[] {"item", "NONE", "required", "100", "date", good, "key", key(8)},
            new String[] {"item", "BA001", "required", "100", "date", good},
            new String[] {"item", "BA001", "required", "100", "date", good, "key", ""},
            new String[] {"item", "BA001", "required", "100", "date", good, "key", "xyz"},
            new String[] {"item", "BA001", "required", "100", "date", good, "key", key(9) + "0"})) {
      assertThat(browser.post("/purchases", fields).statusCode())
          .as(String.join(",", fields))
          .isEqualTo(422);
    }
    assertThat(count("purchase_order")).isEqualTo(1);
    assertThat(count("planned_arrival")).isEqualTo(1);
  }

  @Test
  @DisplayName("入荷は、本数、日付、版の範囲外と型違いを断る。入荷済みへの入荷と、取り消し済みへの入荷は、形を変えて送っても断る")
  void rejectsForgedReceipts() {
    browser.logIn("suzuki", Staff.PASSWORD);
    browser.get("/purchases/P000001/receive");
    var path = "/purchases/P000001/receive";
    for (var fields :
        List.of(
            new String[] {"date", "2026-04-02", "quantity", "100", "version", "1", "key", key(1)},
            new String[] {"date", "2026-03-31", "quantity", "100", "version", "1", "key", key(2)},
            new String[] {"date", "abc", "quantity", "100", "version", "1", "key", key(3)},
            new String[] {"date", "2026-04-01", "quantity", "0", "version", "1", "key", key(4)},
            new String[] {"date", "2026-04-01", "quantity", "x", "version", "1", "key", key(5)},
            new String[] {
              "date", "2026-04-01", "quantity", "100000000000", "version", "1", "key", key(6)
            },
            new String[] {"date", "2026-04-01", "quantity", "100", "version", "1", "key", "bad"},
            new String[] {"date", "2026-04-01", "quantity", "100", "version", "1"})) {
      assertThat(browser.post(path, fields).statusCode())
          .as(String.join(",", fields))
          .isEqualTo(422);
    }
    assertThat(
            browser
                .post(
                    path, "date", "2026-04-01", "quantity", "100", "version", "abc", "key", key(7))
                .statusCode())
        .isEqualTo(400);
    assertThat(count("stock_lot")).isZero();

    var done =
        browser.post(path, "date", "2026-04-01", "quantity", "100", "version", "1", "key", key(8));
    assertThat(done.statusCode()).isEqualTo(303);
    var again =
        browser.post(path, "date", "2026-04-01", "quantity", "100", "version", "1", "key", key(9));
    assertThat(again.statusCode()).isEqualTo(422);
    assertThat(count("stock_lot")).isEqualTo(1);

    var other =
        purchasing
            .record(SATO, new NewPurchase("BA001", 100, null, TODAY.plusDays(3), key(20)))
            .value();
    purchasing.cancel(SATO, other.purchaseNumber(), 1);
    assertThat(
            browser
                .post(
                    "/purchases/" + other.purchaseNumber() + "/receive",
                    "date",
                    "2026-04-01",
                    "quantity",
                    "100",
                    "version",
                    "2",
                    "key",
                    key(21))
                .statusCode())
        .isEqualTo(422);
    assertThat(count("stock_lot")).isEqualTo(1);
  }

  @Test
  @DisplayName("入荷予定日の変更と取り消しも、範囲外と型違いを断る。ない発注は 404")
  void rejectsForgedChanges() {
    browser.logIn("suzuki", Staff.PASSWORD);
    browser.get("/purchases");
    for (var date : List.of("2026-04-02", "2026-07-01", "abc", "")) {
      assertThat(
              browser.post("/purchases/P000001/arrival", "date", date, "version", "1").statusCode())
          .as(date)
          .isEqualTo(422);
    }
    assertThat(
            browser
                .post("/purchases/P000001/arrival", "date", "2026-04-08", "version", "x")
                .statusCode())
        .isEqualTo(400);
    assertThat(browser.post("/purchases/P000001/cancel", "version", "x").statusCode())
        .isEqualTo(400);
    assertThat(browser.get("/purchases/P000099/cancel").statusCode()).isEqualTo(404);
    assertThat(browser.get("/purchases/P000099/receive").statusCode()).isEqualTo(404);
    assertThat(browser.get("/purchases/P000001/arrival?date=2026-04-02").statusCode())
        .isEqualTo(422);
    assertThat(purchasing.find("P000001").orElseThrow().version()).isEqualTo(1);
    assertThat(purchasing.find("P000001").orElseThrow().status()).isEqualTo("pending");
  }

  // ---- 通る流れ ----

  @Test
  @DisplayName("画面から、記録、確かめて取り消し、入荷、入荷予定日の変更が通り、結果の画面に連絡の案内を示す")
  void recordsThroughScreens() {
    browser.logIn("suzuki", Staff.PASSWORD);
    var form = browser.get("/purchases");
    var key = KEY.matcher(form.body());
    assertThat(key.find()).isTrue();
    assertThat(form.body()).contains("data-testid=\"record-form\"");

    var posted =
        browser.post(
            "/purchases",
            "item",
            "BA001",
            "required",
            "120",
            "date",
            "2026-04-10",
            "key",
            key.group(1));
    assertThat(posted.statusCode()).isEqualTo(303);
    var result = browser.get(locationOf(posted));
    assertThat(result.body()).contains("P000002", "花の市場", "03-1111-1111", "人が連絡してください");

    var repeated =
        browser.post(
            "/purchases",
            "item",
            "BA001",
            "required",
            "120",
            "date",
            "2026-04-10",
            "key",
            key.group(1));
    assertThat(repeated.body()).contains("すでに記録しました");
    assertThat(count("purchase_order")).isEqualTo(2);

    var confirm = browser.get("/purchases/P000002/cancel");
    assertThat(confirm.body()).contains("仕入先へは人が連絡してください");
    assertThat(browser.post("/purchases/P000002/cancel", "version", "1").statusCode())
        .isEqualTo(303);
    assertThat(purchasing.find("P000002").orElseThrow().status()).isEqualTo("cancelled");

    var arrival = browser.get("/purchases/P000001/arrival?date=2026-04-08");
    assertThat(arrival.body()).contains("入荷予定日");
    assertThat(
            browser
                .post("/purchases/P000001/arrival", "date", "2026-04-08", "version", "1")
                .statusCode())
        .isEqualTo(303);

    var receiveForm = browser.get("/purchases/P000001/receive");
    var receiveKey = KEY.matcher(receiveForm.body());
    assertThat(receiveKey.find()).isTrue();
    var received =
        browser.post(
            "/purchases/P000001/receive",
            "date",
            "2026-04-01",
            "quantity",
            "90",
            "version",
            "2",
            "key",
            receiveKey.group(1));
    assertThat(received.statusCode()).isEqualTo(303);
    assertThat(browser.get(locationOf(received)).body()).contains("10 本少ない");
  }

  @Test
  @DisplayName("記録した直後に期限切れになる入荷日は、確かめる画面を出し、確かめて送ったときだけ記録する")
  void asksBeforeRecordingExpiredArrival() {
    owner.sql("UPDATE item SET shelf_life_days = 0 WHERE item_code = 'BA001'").update();
    var clock = (TestClock) app.get(java.time.Clock.class);
    // 日を進めるとログインが切れるので、進めてからログインする。
    clock.set("2026-04-02T00:15:00Z");
    try {
      browser.logIn("suzuki", Staff.PASSWORD);
      browser.get("/purchases/P000001/receive");
      var asked =
          browser.post(
              "/purchases/P000001/receive",
              "date",
              "2026-04-01",
              "quantity",
              "100",
              "version",
              "1",
              "key",
              key(30));
      assertThat(asked.statusCode()).isEqualTo(200);
      assertThat(asked.body()).contains("期限を過ぎています");
      assertThat(count("stock_lot")).isZero();

      var confirmed =
          browser.post(
              "/purchases/P000001/receive",
              "date",
              "2026-04-01",
              "quantity",
              "100",
              "version",
              "1",
              "key",
              key(30),
              "confirmed",
              "yes");
      assertThat(confirmed.statusCode()).isEqualTo(303);
      assertThat(count("stock_lot")).isEqualTo(1);
    } finally {
      clock.set(NOW);
    }
  }

  private static String key(int number) {
    return "%032x".formatted(number);
  }
}
