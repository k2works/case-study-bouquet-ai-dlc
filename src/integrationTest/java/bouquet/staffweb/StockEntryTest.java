package bouquet.staffweb;

import static bouquet.testing.WebClient.locationOf;
import static org.assertj.core.api.Assertions.assertThat;

import bouquet.shared.Actor;
import bouquet.stockplanning.NewLot;
import bouquet.stockplanning.StockLot;
import bouquet.stockplanning.StockLot.Origin;
import bouquet.stockplanning.StockPlanning;
import bouquet.testing.Fixtures;
import bouquet.testing.Staff;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import bouquet.testing.WebClient;
import java.net.http.HttpResponse;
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

@Tag("u3")
@DisplayName("在庫予定と廃棄の入口（NFR3.13 から NFR3.15、NFR7.8、NFR11.7、Q5）")
class StockEntryTest {
  private static final String NOW = "2026-04-01T00:15:00Z";
  private static final LocalDate TODAY = LocalDate.of(2026, 4, 1);
  private static final Actor SATO = Actor.staff("sato", true);
  private static final Pattern KEY = Pattern.compile("name=\"key\"[^>]*value=\"([^\"]+)\"");

  private static JdbcClient owner;
  private static TestApp app;
  private static StockPlanning planning;
  private static StockLot lot;

  private WebClient browser;

  @BeforeAll
  static void start() {
    var database = TestDatabase.migrated();
    owner = database.asOwner();
    app = TestApp.web(database.app(), new TestClock(NOW));
    Staff.createSatoWithPassword(app);
    Staff.createWithPassword(app, "suzuki", "鈴木", false);
    planning = app.get(StockPlanning.class);
  }

  @AfterAll
  static void stop() {
    app.close();
  }

  @BeforeEach
  void open() {
    Fixtures.clearBusinessData(owner);
    Fixtures.item(owner, "BA001", 3);
    lot =
        planning
            .receiveLot(SATO, new NewLot("BA001", TODAY.minusDays(3), 90, Origin.PURCHASE, "P-1"))
            .value();
    browser = new WebClient(app.port());
  }

  private static List<String> screens() {
    return List.of(
        "/today",
        "/forecast",
        "/forecast?days=30",
        "/disposals",
        "/items/BA001/lots",
        "/lots/" + lot.lotId() + "/correction",
        "/lots/" + lot.lotId() + "/dispose?quantity=5",
        "/disposal-rates?from=2026-03-25&to=2026-03-31",
        "/basic-info/stock");
  }

  private static List<String> posts() {
    return List.of("/lots/X/dispose", "/lots/X/correction", "/basic-info/stock");
  }

  // ---- 入れる人 ----

  @Test
  @DisplayName("ログインしていなければ、どの画面も操作も開かず、ログインを求める（NFR3.13）")
  void requiresLogin() {
    for (var path : screens()) {
      var response = browser.get(path);
      assertThat(locationOf(response)).as(path).startsWith("/login");
    }
    for (var path : posts()) {
      browser.get("/login");
      assertThat(browser.post(path, "quantity", "1").statusCode()).as(path).isIn(303, 401);
    }
    assertThat(stockChanges()).isEqualTo(1);
  }

  @Test
  @DisplayName("得意先の ID では入れず、どの画面も開かない（NFR3.14）")
  void refusesCustomerId() {
    var response = browser.logIn("customer-0001", Staff.PASSWORD);

    assertThat(response.statusCode()).isEqualTo(401);
    for (var path : screens()) {
      assertThat(locationOf(browser.get(path))).as(path).startsWith("/login");
    }
  }

  @Test
  @DisplayName("管理者でない担当者も、すべての画面を開ける（Q5）")
  void allowsAnyStaffMember() {
    browser.logIn("suzuki", Staff.PASSWORD);

    for (var path : screens()) {
      assertThat(browser.get(path).statusCode()).as(path).isEqualTo(200);
    }
  }

  // ---- 範囲の外と型違い ----

  @Test
  @DisplayName("本数、日数、日付、期間、理由が範囲の外か型違いなら、サーバーでも断り、何も変えない（NFR3.15）")
  void rejectsOutOfRangeInput() {
    browser.logIn("suzuki", Staff.PASSWORD);
    var base = "/lots/" + lot.lotId();
    var version = String.valueOf(lot.version());
    for (var quantity : List.of("0", "-1", "abc", "1.5", "", "99999999999", "91")) {
      browser.get(base + "/dispose?quantity=5");
      var response =
          browser.post(
              base + "/dispose", "quantity", quantity, "version", version, "key", "k-" + quantity);
      assertThat(response.statusCode()).as("廃棄 " + quantity).isEqualTo(422);
    }
    for (var reason : List.of("", "weird", "DAMAGED ")) {
      browser.get(base + "/correction");
      var response =
          browser.post(
              base + "/correction",
              "quantity",
              "80",
              "reason",
              reason,
              "version",
              version,
              "key",
              "k-r");
      assertThat(response.statusCode()).as("理由 " + reason).isEqualTo(422);
    }
    browser.get(base + "/correction");
    assertThat(
            browser
                .post(
                    base + "/correction",
                    "quantity",
                    "x",
                    "reason",
                    "miscounted",
                    "version",
                    version)
                .statusCode())
        .isEqualTo(422);
    assertThat(
            browser
                .post(
                    base + "/correction",
                    "quantity",
                    "80",
                    "reason",
                    "miscounted",
                    "version",
                    "abc")
                .statusCode())
        .isEqualTo(400);

    assertThat(browser.get("/forecast?days=91").statusCode()).isEqualTo(422);
    assertThat(browser.get("/forecast?days=0").statusCode()).isEqualTo(422);
    assertThat(browser.get("/forecast?days=abc").body()).contains("日数は 1 から 90 の間で選んでください。");
    assertThat(browser.get("/disposal-rates?from=2026-03-31&to=2026-03-25").statusCode())
        .isEqualTo(422);
    assertThat(browser.get("/disposal-rates?from=2026-13-45&to=2026-03-25").statusCode())
        .isEqualTo(422);

    browser.get("/basic-info/stock");
    for (var fields :
        List.of(
            new String[] {"itemCode", "BA001", "arrivalDate", "2026-04-02", "quantity", "10"},
            new String[] {"itemCode", "BA001", "arrivalDate", "2026-04-01", "quantity", "0"},
            new String[] {"itemCode", "BA001", "arrivalDate", "abc", "quantity", "10"},
            new String[] {"itemCode", "NONE", "arrivalDate", "2026-04-01", "quantity", "10"},
            new String[] {"itemCode", "BA001", "arrivalDate", "2026-04-01", "quantity", "x"})) {
      assertThat(browser.post("/basic-info/stock", fields).statusCode()).isEqualTo(422);
    }

    assertThat(stockChanges()).isEqualTo(1);
    assertThat(planning.findLot(lot.lotId()).orElseThrow().remainingQuantity()).isEqualTo(90);
  }

  // ---- 廃棄の流れ ----

  @Test
  @DisplayName("確かめの画面で、品名と本数と残りを示し、送ると廃棄を 1 件記録して一覧へ進む（BR14.1）")
  void disposesAfterConfirmation() {
    browser.logIn("suzuki", Staff.PASSWORD);

    var confirmation = browser.get("/lots/" + lot.lotId() + "/dispose?quantity=30");

    assertThat(confirmation.statusCode()).isEqualTo(200);
    assertThat(confirmation.body()).contains("BA001", "30本", "廃棄", "取り消しはありません", "在庫数の修正");
    var key = keyIn(confirmation);
    var done =
        browser.post(
            "/lots/" + lot.lotId() + "/dispose", "quantity", "30", "version", "1", "key", key);
    assertThat(done.statusCode()).isEqualTo(303);
    assertThat(browser.get(locationOf(done)).body()).contains("30本を廃棄しました", "残り 60本");
    assertThat(planning.findLot(lot.lotId()).orElseThrow().remainingQuantity()).isEqualTo(60);
  }

  @Test
  @DisplayName("同じ印を 2 回送ると、2 回目は何も変えず「すでに記録しました」と、1 回目の内容を示す（NFR7.8）")
  void showsDuplicateSubmission() {
    browser.logIn("suzuki", Staff.PASSWORD);
    var key = keyIn(browser.get("/lots/" + lot.lotId() + "/dispose?quantity=30"));
    browser.post("/lots/" + lot.lotId() + "/dispose", "quantity", "30", "version", "1", "key", key);

    var again =
        browser.post(
            "/lots/" + lot.lotId() + "/dispose", "quantity", "30", "version", "1", "key", key);

    assertThat(again.statusCode()).isEqualTo(200);
    assertThat(again.body()).contains("すでに記録しました", "BA001", "30本");
    assertThat(planning.findLot(lot.lotId()).orElseThrow().remainingQuantity()).isEqualTo(60);
    assertThat(stockChanges()).isEqualTo(2);
  }

  @Test
  @DisplayName("本数が残りより多ければ、断って残りを示す。先に変わっていたら、何も変えずに知らせる（BR14.1、BR15.6）")
  void explainsRefusals() {
    browser.logIn("suzuki", Staff.PASSWORD);

    var tooMany = browser.get("/lots/" + lot.lotId() + "/dispose?quantity=91");
    assertThat(tooMany.statusCode()).isEqualTo(422);
    assertThat(tooMany.body()).contains("残りは 90 本です。");

    var sato = new WebClient(app.port());
    sato.logIn(Staff.SATO, Staff.PASSWORD);
    sato.get("/lots/" + lot.lotId() + "/correction");
    sato.post(
        "/lots/" + lot.lotId() + "/correction",
        "quantity",
        "80",
        "reason",
        "miscounted",
        "version",
        "1");
    var stale =
        browser.post(
            "/lots/" + lot.lotId() + "/dispose", "quantity", "5", "version", "1", "key", "k-stale");
    assertThat(stale.statusCode()).isEqualTo(409);
    assertThat(stale.body()).contains("先に変わっています。最新の本数を確かめてください。", "佐藤さん");
    assertThat(planning.findLot(lot.lotId()).orElseThrow().remainingQuantity()).isEqualTo(80);
  }

  // ---- 使い始めの在庫 ----

  @Test
  @DisplayName("S8 の手元の在庫で、使い始めの在庫を登録し、同じ印の 2 回目は記録しない（US1.5、NFR7.8）")
  void registersInitialStock() {
    browser.logIn("suzuki", Staff.PASSWORD);
    var form = browser.get("/basic-info/stock");
    assertThat(form.body()).contains("手元の在庫", "BA001");
    var key = keyIn(form);

    var done =
        browser.post(
            "/basic-info/stock",
            "itemCode",
            "BA001",
            "arrivalDate",
            "2026-03-31",
            "quantity",
            "40",
            "key",
            key);
    var again =
        browser.post(
            "/basic-info/stock",
            "itemCode",
            "BA001",
            "arrivalDate",
            "2026-03-31",
            "quantity",
            "40",
            "key",
            key);

    assertThat(done.statusCode()).isEqualTo(303);
    assertThat(browser.get(locationOf(done)).body()).contains("BA001", "40本を登録しました");
    assertThat(again.statusCode()).isEqualTo(200);
    assertThat(again.body()).contains("すでに記録しました");
    assertThat(stockChanges()).isEqualTo(2);
  }

  private static String keyIn(HttpResponse<String> response) {
    var found = KEY.matcher(response.body());
    assertThat(found.find()).as("送信の印").isTrue();
    return found.group(1);
  }

  private static int stockChanges() {
    return owner.sql("SELECT count(*) FROM stock_change").query(Integer.class).single();
  }
}
