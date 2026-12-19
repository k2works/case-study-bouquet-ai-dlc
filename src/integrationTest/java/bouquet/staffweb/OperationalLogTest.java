package bouquet.staffweb;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.accounts.Accounts;
import bouquet.shared.Actor;
import bouquet.shared.Result;
import bouquet.testing.Staff;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import bouquet.testing.WebClient;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.locks.LockSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Tag("u1")
@DisplayName("動作の記録（NFR4.2、NFR10.1、NFR10.2、NFR10.4 から NFR10.6）")
class OperationalLogTest {
  private static final JsonMapper JSON = new JsonMapper();

  @TempDir private Path directory;

  private final TestDatabase database = TestDatabase.migrated();
  private final TestClock clock = new TestClock("2026-04-06T00:20:00Z");

  @Test
  @DisplayName("ログインの出来事を、担当者 ID と理由だけで残し、登録のない ID は残さない")
  void logsLoginEvents() throws IOException {
    try (var app = start()) {
      Staff.createSatoWithPassword(app);
      var browser = new WebClient(app.port());
      browser.logIn("himitsu-id", "himitsu-no-kotoba");
      browser.logIn(Staff.SATO, Staff.PASSWORD);
      browser.get("/basic-info/items");
      browser.post("/logout");
      browser.logIn(Staff.SATO, Staff.PASSWORD);
      clock.advance(Duration.ofHours(8));
      browser.get("/basic-info/items");
      browser.logIn(Staff.SATO, Staff.PASSWORD);
      app.get(Accounts.class).reissueAdminPassword(Actor.system("test"), Staff.SATO).value();
      for (var i = 0; i < 6; i++) {
        browser.logIn(Staff.SATO, "himitsu-no-kotoba");
      }
    }

    assertThat(
            events("login.").stream()
                .map(line ->
                    text(line, "event") + " " + text(line, "staffId") + " " + text(line, "reason")))
        .containsExactly(
            "login.failed 登録のない ID -",
            "login.succeeded sato -",
            "login.ended sato ログアウト",
            "login.succeeded sato -",
            "login.ended sato 期限",
            // 準備でパスワードを決めたときのログイン。次のログインで片付く。
            "login.ended sato 期限",
            "login.succeeded sato -",
            "login.ended sato 出し直し",
            "login.failed sato -",
            "login.failed sato -",
            "login.failed sato -",
            "login.failed sato -",
            "login.failed sato -",
            "login.locked sato -",
            "login.failed sato -");
    assertThat(events("login.locked").getFirst().get("level").asString()).isEqualTo("WARN");
    assertThat(allText()).doesNotContain("himitsu");
  }

  @Test
  @DisplayName("要求は、入口の決まった名前で 1 行だけ残す。値と問い合わせの文字は残さない")
  void logsRequests() throws IOException {
    try (var app = start()) {
      Staff.createSatoWithPassword(app);
      var browser = new WebClient(app.port());
      browser.logIn(Staff.SATO, Staff.PASSWORD);
      browser.get("/basic-info/suppliers?page=himitsu");
      browser.get("/basic-info/suppliers/new");
      browser.post("/basic-info/suppliers/new", "name", "", "contact", "himitsu-contact");
      browser.get("/health/live");
      browser.get("/health/ready");
      assertThat(browser.get("/himitsu-page").body()).contains(text(last("request."), "requestId"));
    }

    var lines = events("request.completed");
    assertThat(
            lines.stream()
                .map(line ->
                    "%s %s %s %s %s"
                        .formatted(
                            text(line, "method"),
                            text(line, "route"),
                            text(line, "status"),
                            text(line, "staffId"),
                            text(line, "refusal"))))
        .containsExactly(
            "GET /login 200 - -",
            "POST /login 303 - -",
            "GET /basic-info/suppliers 200 sato -",
            "GET /basic-info/suppliers/new 200 sato -",
            "POST /basic-info/suppliers/new 422 sato invalid-input",
            "GET (登録のない入口) 404 sato -");
    assertThat(lines)
        .allSatisfy(line -> {
          assertThat(text(line, "requestId")).hasSize(10);
          assertThat(line.get("durationMillis").isNumber()).isTrue();
          assertThat(text(line, "level")).isEqualTo("INFO");
          assertThat(text(line, "time")).matches("\\d{4}-\\d\\d-\\d\\dT.*\\+09:00");
        });
    assertThat(allText()).doesNotContain("himitsu", "佐藤");
  }

  @Test
  @DisplayName("保存場所の失敗は、番号と決まりの名前だけを残し、画面と同じ問い合わせ番号で探せる")
  void logsFailuresWithoutValues() throws IOException {
    String shown;
    try (var app = start()) {
      Staff.createSatoWithPassword(app);
      var browser = new WebClient(app.port());
      browser.logIn(Staff.SATO, Staff.PASSWORD);
      browser.get("/basic-info/suppliers/new");
      database
          .asOwner()
          .sql(
              "ALTER TABLE operation_entry ADD CONSTRAINT stop_test CHECK (content = '') NOT VALID")
          .update();
      var response =
          browser.post(
              "/basic-info/suppliers/new",
              "supplierId",
              app.get(bouquet.catalog.Catalog.class).newSupplierId(),
              "name",
              "himitsu-name",
              "contact",
              "himitsu-contact");
      assertThat(response.statusCode()).isEqualTo(500);
      shown = response.body();
    }

    var line = last("request.failed");
    assertThat(shown).contains(text(line, "requestId"));
    assertThat(text(line, "level")).isEqualTo("ERROR");
    assertThat(text(line, "route")).isEqualTo("/basic-info/suppliers/new");
    var error = line.get("error");
    assertThat(text(error, "sqlState")).isEqualTo("23514");
    assertThat(text(error, "constraint")).isEqualTo("stop_test");
    assertThat(text(error, "type")).contains("DataIntegrityViolationException");
    assertThat(text(error, "location")).contains("bouquet.");
    assertThat(events("request.completed")).noneMatch(one -> text(one, "status").equals("500"));
    assertThat(allText()).doesNotContain("himitsu", "INSERT INTO");
  }

  @Test
  @DisplayName("起動と停止を、版、確認用の日付、待ち受けの場所とともに残す")
  void logsStartAndStop() throws IOException {
    start().close();

    var started = last("app.started");
    assertThat(text(started, "version")).isNotEqualTo("-");
    assertThat(text(started, "businessDate")).isEqualTo("2026-04-01");
    assertThat(text(started, "address")).startsWith("127.0.0.1:");
    assertThat(last("app.stopped").get("durationMillis").isNumber()).isTrue();
  }

  @Test
  @DisplayName("2 秒を超えた要求は、警告として残す")
  void warnsSlowRequests() throws IOException {
    StaffIdentifier slow =
        token -> {
          LockSupport.parkNanos(Duration.ofMillis(2_100).toNanos());
          return Result.refused(Accounts.NOT_LOGGED_IN);
        };
    try (var app =
        TestApp.web(
            database.app(),
            clock,
            target ->
                target.registerBean(
                    "slowIdentifier",
                    StaffIdentifier.class,
                    () -> slow,
                    definition -> definition.setPrimary(true)),
            "bouquet.log-directory=" + directory)) {
      var browser = new WebClient(app.port());
      browser.setCookie("bouquet_pure_staff", "x");
      browser.get("/basic-info/items");
    }

    var line = last("request.completed");
    assertThat(text(line, "route")).isEqualTo("/basic-info/items");
    assertThat(text(line, "refusal")).isEqualTo("not-logged-in");
    assertThat(text(line, "level")).isEqualTo("WARN");
  }

  @Test
  @DisplayName("30 日を過ぎた記録は、長く止めていた後の起動でも消す")
  void deletesOldFiles() throws IOException {
    clock.set(Instant.now().toString());
    var today = LocalDate.now(ZoneId.of("Asia/Tokyo"));
    for (var days : List.of(20, 40, 200)) {
      Files.writeString(directory.resolve("bouquet." + today.minusDays(days) + ".json"), "{}\n");
    }

    start().close();

    try (var files = Files.list(directory)) {
      assertThat(files.map(file -> file.getFileName().toString()))
          .containsExactlyInAnyOrder(
              "bouquet." + today + ".json", "bouquet." + today.minusDays(20) + ".json");
    }
  }

  private TestApp start() {
    return TestApp.web(
        database.app(),
        clock,
        "bouquet.business-date=2026-04-01",
        "bouquet.log-directory=" + directory);
  }

  private List<JsonNode> events(String prefix) throws IOException {
    var found = new ArrayList<JsonNode>();
    for (var line : allText().lines().toList()) {
      var json = JSON.readTree(line);
      if (text(json, "event").startsWith(prefix)) {
        found.add(json);
      }
    }
    return found;
  }

  private JsonNode last(String prefix) throws IOException {
    return events(prefix).getLast();
  }

  private String allText() throws IOException {
    try (var files = Files.list(directory)) {
      var file = files.toList();
      assertThat(file).hasSize(1);
      assertThat(file.getFirst().getFileName().toString())
          .matches("bouquet\\.\\d{4}-\\d\\d-\\d\\d\\.json");
      return Files.readString(file.getFirst()).strip();
    }
  }

  private static String text(JsonNode json, String name) {
    var value = json.get(name);
    return value == null ? "-" : value.asString();
  }
}
