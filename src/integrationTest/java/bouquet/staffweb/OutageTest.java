package bouquet.staffweb;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.accounts.Accounts;
import bouquet.shared.Result;
import bouquet.testing.Staff;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import bouquet.testing.WebClient;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.testcontainers.DockerClientFactory;

@Tag("u1")
@DisplayName("保存場所が使えないときと、休止のとき（BR1.7、BR3.9、NFR9.2、NFR10.3）")
class OutageTest {
  private static final String NOW = "2026-04-06T00:20:00Z";

  @Test
  @DisplayName("保存場所が止まっても仕組みは答え、入力を残し、戻れば起動し直さずに続けられる")
  void survivesDatabaseOutage() {
    var database = TestDatabase.separateContainer();
    var docker = DockerClientFactory.instance().client();
    var containerId = database.container().getContainerId();
    try (var app = TestApp.web(database.app(), new TestClock(NOW))) {
      Staff.createSatoWithPassword(app);
      var browser = new WebClient(app.port());
      browser.logIn(Staff.SATO, Staff.PASSWORD);
      browser.get("/basic-info/suppliers/new");
      assertThat(browser.get("/health/ready").body()).isEqualTo("UP");

      docker.pauseContainerCmd(containerId).exec();
      try {
        assertThat(browser.get("/health/live").body()).isEqualTo("UP");
        var ready = browser.get("/health/ready");
        assertThat(ready.statusCode()).isEqualTo(503);
        assertThat(ready.body()).isEqualTo("DOWN");
        var saved =
            browser.post("/basic-info/suppliers/new", "name", "花の市場", "contact", "03-1111-1111");
        assertThat(saved.statusCode()).isEqualTo(503);
        assertThat(saved.body())
            .contains("保存できませんでした。何も変わっていません。もう一度お試しください。")
            .contains("value=\"花の市場\"", "value=\"03-1111-1111\"", "問い合わせ番号")
            .doesNotContain("Exception", "SQL");
        assertThat(browser.get("/basic-info/suppliers").body()).contains("読み込めませんでした。", "もう一度読み込む");
        var login = new WebClient(app.port()).logIn(Staff.SATO, Staff.PASSWORD);
        assertThat(login.statusCode()).isEqualTo(503);
        assertThat(login.body()).contains("value=\"sato\"").doesNotContain(Staff.PASSWORD);
      } finally {
        docker.unpauseContainerCmd(containerId).exec();
      }

      waitUntilReady(browser);
      assertThat(browser.get("/basic-info/suppliers").statusCode()).isEqualTo(200);
    } finally {
      database.container().stop();
    }
  }

  @Test
  @DisplayName("休止中という答えが返ったら、その文だけの画面を示す")
  void showsSuspendedPage() {
    var database = TestDatabase.migrated();
    try (var app =
        TestApp.web(
            database.app(),
            new TestClock(NOW),
            context ->
                context.registerBean(
                    "suspended",
                    StaffIdentifier.class,
                    () -> token -> Result.refused(Accounts.SERVICE_SUSPENDED),
                    definition -> definition.setPrimary(true)))) {
      Staff.createSatoWithPassword(app);
      var browser = new WebClient(app.port());
      browser.logIn(Staff.SATO, Staff.PASSWORD);

      var response = browser.get("/basic-info/items");

      assertThat(response.statusCode()).isEqualTo(503);
      assertThat(response.body()).contains("ただいま休止しています。管理者に連絡してください。");
    }
  }

  private static void waitUntilReady(WebClient browser) {
    var limit = Instant.now().plus(Duration.ofSeconds(60));
    while (browser.get("/health/ready").statusCode() != 200) {
      assertThat(Instant.now()).isBefore(limit);
    }
  }
}
