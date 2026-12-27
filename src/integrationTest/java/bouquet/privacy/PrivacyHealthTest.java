package bouquet.privacy;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.shared.ServiceFlag;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import bouquet.testing.TestLog;
import bouquet.testing.WebClient;
import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@Tag("u8")
@DisplayName("動いているかの確かめに、休止の表を含める（NFR10.41。1 つの文のまま）")
class PrivacyHealthTest {
  @TempDir private Path directory;

  private final TestDatabase database = TestDatabase.separateContainer();

  @Test
  @DisplayName("休止の表が欠けると準備できていないと答え、どの読み取りかを記録に残す。休止の間は表に触れず UP suspended")
  void failsWhenTheServiceStateTableIsMissing() throws IOException {
    var owner = database.asOwner();
    try (var app =
        TestApp.web(
            database.app(),
            new TestClock("2026-12-25T17:00:00Z"),
            "bouquet.log-directory=" + directory,
            "bouquet.ledger.directory=" + directory.resolve("ledger"))) {
      var browser = new WebClient(app.port());
      assertThat(browser.get("/health/ready").body()).isEqualTo("UP");

      owner.sql("ALTER TABLE service_state RENAME TO service_state_away").update();
      assertThat(browser.get("/health/ready").statusCode()).isEqualTo(503);

      // 休止の間は、保存場所に触れない（表がなくても UP suspended）。
      app.get(ServiceFlag.class).suspend(ServiceFlag.RESTORING);
      assertThat(browser.get("/health/ready").body()).isEqualTo("UP suspended");
      app.get(ServiceFlag.class).clear();

      owner.sql("ALTER TABLE service_state_away RENAME TO service_state").update();
      assertThat(browser.get("/health/ready").body()).isEqualTo("UP");
    }

    var failures = TestLog.read(directory).events("health.failed");
    assertThat(failures).hasSize(1);
    assertThat(failures.get(0).get("probe").asString()).isEqualTo("service_state");
  }
}
