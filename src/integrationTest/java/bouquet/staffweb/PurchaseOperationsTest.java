package bouquet.staffweb;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.purchasing.NewPurchase;
import bouquet.purchasing.Purchasing;
import bouquet.shared.Actor;
import bouquet.testing.Fixtures;
import bouquet.testing.LoggedOperation;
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

@Tag("u4")
@DisplayName("発注の操作の種類、動作の記録、今日の作業、メニュー（BR26、BR27.3、NFR10.12 から NFR10.14）")
class PurchaseOperationsTest {
  private static final Actor SATO = Actor.staff("sato", true);
  private static final String NOW = "2026-04-01T00:15:00Z";
  private static final LocalDate TODAY = LocalDate.of(2026, 4, 1);
  private static final String KEY_1 = "00000000000000000000000000000001";
  private static final String KEY_2 = "00000000000000000000000000000002";
  private static final String KEY_3 = "00000000000000000000000000000003";

  @TempDir private Path directory;

  private final TestDatabase database = TestDatabase.migrated();
  private final TestClock clock = new TestClock(NOW);

  private TestApp start() {
    var app = TestApp.web(database.app(), clock, "bouquet.log-directory=" + directory);
    var owner = database.asOwner();
    Fixtures.clearBusinessData(owner);
    Fixtures.item(owner, "BA001", 3);
    Staff.createSatoWithPassword(app);
    Staff.createWithPassword(app, "suzuki", "鈴木", false);
    return app;
  }

  @Test
  @DisplayName("操作の種類 4 つが操作の記録に載り、拒み、二重の送信、途中の失敗を出来事として残し、個人の情報を出さない")
  void logsOperationsAndEvents() throws IOException {
    try (var app = start()) {
      var browser = new WebClient(app.port());
      browser.logIn("suzuki", Staff.PASSWORD);
      browser.get("/purchases");
      var recorded = record(browser, KEY_1, "100");
      assertThat(recorded.statusCode()).isEqualTo(303);
      record(browser, KEY_1, "100");
      assertThat(record(browser, KEY_2, "0").statusCode()).isEqualTo(422);
      browser.post("/purchases/P000001/arrival", "date", "2026-04-08", "version", "1");
      browser.post("/purchases/P000001/cancel", "version", "2");
      database
          .asOwner()
          .sql(
              """
              CREATE FUNCTION purchase_test_fail() RETURNS trigger LANGUAGE plpgsql AS $$
              BEGIN RAISE EXCEPTION 'injected failure'; END $$
              """)
          .update();
      database
          .asOwner()
          .sql(
              "CREATE TRIGGER purchase_test_fail BEFORE INSERT ON purchase_order"
                  + " FOR EACH ROW EXECUTE FUNCTION purchase_test_fail()")
          .update();
      try {
        record(browser, KEY_3, "100");
      } finally {
        database.asOwner().sql("DROP TRIGGER purchase_test_fail ON purchase_order").update();
        database.asOwner().sql("DROP FUNCTION purchase_test_fail()").update();
      }
    }

    var log = TestLog.read(directory);
    assertThat(log.text()).contains("purchase.duplicate-submission");
    assertThat(log.events("purchase.duplicate-submission")).hasSize(1);
    assertThat(log.last("purchase.duplicate-submission").get("kind").asString())
        .isEqualTo("record");
    var rejected = log.last("purchase.rejected");
    assertThat(rejected.get("kind").asString()).isEqualTo("record");
    assertThat(rejected.get("reason").asString()).isEqualTo("invalid-input");
    var failed = log.last("purchase.failed");
    assertThat(failed.get("stage").asString()).isEqualTo("insert-order");
    assertThat(failed.get("exception").asString()).contains("Exception");
    assertThat(log.text()).doesNotContain("03-1111-1111", "花の市場", KEY_1, KEY_2, KEY_3);

    assertThat(
            LoggedOperation.readAll(database.asOwner()).stream()
                .map(LoggedOperation::operationKind)
                .toList())
        .containsSubsequence("purchase.recorded", "purchase.arrival-changed", "purchase.cancelled");
  }

  @Test
  @DisplayName("操作の記録の画面に、操作の種類の名前が載る")
  void namesAreShown() {
    try (var app = start()) {
      var browser = new WebClient(app.port());
      browser.logIn("suzuki", Staff.PASSWORD);
      record(browser, KEY_1, "100");
      browser.post("/purchases/P000001/cancel", "version", "1");
      var page = browser.get("/operation-log").body();
      assertThat(page).contains("発注の記録", "発注の取り消し");
    }
  }

  @Test
  @DisplayName("今日の作業に、未入荷の知らせと今日の入荷予定の件数が出て、メニューに発注と入荷がある")
  void todayWorkShowsPurchases() {
    try (var app = start()) {
      var purchasing = app.get(Purchasing.class);
      purchasing
          .record(SATO, new NewPurchase("BA001", 100, null, TODAY.plusDays(3), KEY_1))
          .value();
      purchasing
          .record(SATO, new NewPurchase("BA001", 100, null, TODAY.plusDays(5), KEY_2))
          .value();
      clock.set("2026-04-06T00:15:00Z");
      var browser = new WebClient(app.port());
      browser.logIn("suzuki", Staff.PASSWORD);

      var today = browser.get("/today").body();
      assertThat(today)
          .contains("未入荷", "P000001", "今日の入荷予定")
          .contains("href=\"/purchases\"", "href=\"/receipts\"");
      assertThat(today.indexOf("P000001")).isPositive();
      assertThat(browser.get("/items/BA001/forecast").body()).contains("/purchases?item=BA001");
    }
  }

  private static java.net.http.HttpResponse<String> record(
      WebClient browser, String key, String required) {
    return browser.post(
        "/purchases", "item", "BA001", "required", required, "date", "2026-04-10", "key", key);
  }
}
