package bouquet.staffweb;

import static bouquet.testing.WebClient.locationOf;
import static org.assertj.core.api.Assertions.assertThat;

import bouquet.accounts.CustomerAccounts;
import bouquet.ordering.OrderRequest;
import bouquet.ordering.Ordering;
import bouquet.privacy.StalledRequests;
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
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@Tag("u8")
@DisplayName("S9 の「個人情報を消す」（BR46.1、BR46.6、BR47.3、AC9.2.2、AC9.2.3、NFR3.44、NFR3.45）")
class ErasureScreensTest {
  private static final String SECRET_WORD = "ひみつの届け先";
  private static final String PASSWORD_TEXT = "とても長いパスワード 12345";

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

  private String customer(TestApp app, String key) {
    app.get(CustomerAccounts.class)
        .register("消去 太郎", key + "@example.com", new Secret(PASSWORD_TEXT));
    return database
        .asOwner()
        .sql("SELECT customer_id FROM customer WHERE email = :e")
        .param("e", key + "@example.com")
        .query(String.class)
        .single();
  }

  private String orderOf(TestApp app, String customerId, String key) {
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

  private int version(String customerId) {
    return database
        .asOwner()
        .sql("SELECT version FROM customer WHERE customer_id = :id")
        .param("id", customerId)
        .query(Integer.class)
        .single();
  }

  private boolean erased(String customerId) {
    return database
            .asOwner()
            .sql(
                "SELECT count(*) FROM customer WHERE customer_id = :id AND anonymized_at IS NOT NULL")
            .param("id", customerId)
            .query(Integer.class)
            .single()
        == 1;
  }

  @Test
  @DisplayName("小窓は何も変えない。消えるもの、残るもの、元に戻せないことを示す。実行で消え、結果が状態で出て、二重の実行は断る")
  void confirmsAndErases() throws IOException {
    try (var app = start()) {
      var id = customer(app, "plain");
      var staff = new WebClient(app.port());
      staff.logIn("suzuki", Staff.PASSWORD);

      var ask = staff.get("/customers/" + id + "/erasure");
      assertThat(ask.statusCode()).isEqualTo(200);
      assertThat(ask.body())
          .contains("消えるもの")
          .contains("残るもの")
          .contains("元に戻せません")
          .contains("やめる")
          .contains("data-testid=\"confirm\"");
      assertThat(ask.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
      assertThat(erased(id)).isFalse();
      assertThat(staff.get("/customers/" + id + "/erasure").statusCode()).isEqualTo(200);
      assertThat(erased(id)).isFalse();

      var noCsrf =
          staff.postWithoutCsrf(
              "/customers/" + id + "/erasure", "version", String.valueOf(version(id)));
      assertThat(noCsrf.statusCode()).isEqualTo(403);
      assertThat(erased(id)).isFalse();

      var done =
          staff.post("/customers/" + id + "/erasure", "version", String.valueOf(version(id)));
      assertThat(done.statusCode()).isEqualTo(303);
      assertThat(locationOf(done)).isEqualTo("/customers?erasure=completed");
      assertThat(erased(id)).isTrue();
      var after = staff.get(locationOf(done));
      assertThat(after.body()).contains("role=\"status\"").contains("個人情報を消しました。");

      var twice = staff.post("/customers/" + id + "/erasure", "version", "1");
      assertThat(twice.statusCode()).isEqualTo(409);
      assertThat(twice.body()).contains("すでに消してあります").contains("role=\"alert\"");
    }
    assertThat(TestLog.read(directory.resolve("logs")).text()).doesNotContain("消去 太郎");
  }

  @Test
  @DisplayName("出荷前の受注があれば、実行を出さず、注文番号と状態と S6 へのリンクを示す。実行を送っても消えない")
  void refusesWhileUnshippedOrdersRemain() {
    try (var app = start()) {
      var id = customer(app, "busy");
      var number = orderOf(app, id, "busy-1");
      var staff = new WebClient(app.port());
      staff.logIn("suzuki", Staff.PASSWORD);

      var ask = staff.get("/customers/" + id + "/erasure");
      assertThat(ask.statusCode()).isEqualTo(422);
      assertThat(ask.body())
          .contains("role=\"alert\"")
          .contains(number)
          .contains("/orders/" + number)
          .contains("受付済み")
          .doesNotContain("data-testid=\"confirm\"");

      var post =
          staff.post("/customers/" + id + "/erasure", "version", String.valueOf(version(id)));
      assertThat(post.statusCode()).isEqualTo(422);
      assertThat(post.body()).contains(number);
      assertThat(erased(id)).isFalse();
    }
  }

  @Test
  @DisplayName("止まっている求めの枠は、得意先の番号と求めた日だけを示し、「もう一度行う」で最後まで行う")
  void resumesStalledRequest() {
    try (var app = start()) {
      var id = customer(app, "stalled");
      StalledRequests.stallChecking(
          directory.resolve("ledger"), id, Instant.parse("2026-03-30T00:00:00Z"));
      var staff = new WebClient(app.port());
      staff.logIn("suzuki", Staff.PASSWORD);

      var page = staff.get("/customers");
      assertThat(page.body())
          .contains("途中で止まっている消去")
          .contains("得意先は、終わるまでログインできません。")
          .contains(id)
          .contains("もう一度行う")
          .doesNotContain("消去 太郎");

      var resumed = staff.post("/customers/" + id + "/erasure/resume");
      assertThat(resumed.statusCode()).isEqualTo(303);
      assertThat(locationOf(resumed)).isEqualTo("/customers?erasure=resumed");
      assertThat(erased(id)).isTrue();
      var after = staff.get("/customers");
      assertThat(after.body()).doesNotContain("途中で止まっている消去");
    }
  }

  @Test
  @DisplayName("得意先の番号の形が違えば 404。検索の語は GET のまま、記録に出ない")
  void rejectsMalformedIdsAndKeepsSearchWordsOut() throws IOException {
    try (var app = start()) {
      customer(app, "word");
      var staff = new WebClient(app.port());
      staff.logIn("suzuki", Staff.PASSWORD);
      staff.get("/customers");
      assertThat(staff.get("/customers/not-an-id/erasure").statusCode()).isEqualTo(404);
      assertThat(staff.post("/customers/not-an-id/erasure/resume").statusCode()).isEqualTo(404);
      assertThat(
              staff
                  .get(
                      "/customers?q="
                          + java.net.URLEncoder.encode(
                              "消去", java.nio.charset.StandardCharsets.UTF_8))
                  .statusCode())
          .isEqualTo(200);
    }
    assertThat(TestLog.read(directory.resolve("logs")).text())
        .doesNotContain("消去 太郎")
        .doesNotContain("q=消去");
  }
}
