package bouquet.staffweb;

import static org.assertj.core.api.Assertions.assertThat;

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

@Tag("u6")
@DisplayName("動いているかの確かめに、履歴の表を含める（NFR10.26、NFR5.11）")
class DeliveryChangeHealthTest {
  @TempDir private Path directory;

  private final TestDatabase database = TestDatabase.separateContainer();

  @Test
  @DisplayName("履歴の表が欠けると準備できていないと答え、どの読み取りかを記録に残す")
  void failsWhenTheHistoryTableIsMissing() throws IOException {
    var owner = database.asOwner();
    try (var app =
        TestApp.web(
            database.app(),
            new TestClock("2026-04-01T00:15:00Z"),
            "bouquet.log-directory=" + directory)) {
      var browser = new WebClient(app.port());
      assertThat(browser.get("/health/ready").body()).isEqualTo("UP");

      owner.sql("ALTER TABLE order_delivery_change RENAME TO order_delivery_change_away").update();
      assertThat(browser.get("/health/ready").statusCode()).isEqualTo(503);
      owner.sql("ALTER TABLE order_delivery_change_away RENAME TO order_delivery_change").update();
      assertThat(browser.get("/health/ready").body()).isEqualTo("UP");
    }

    var failures = TestLog.read(directory).events("health.failed");
    assertThat(failures).hasSize(1);
    assertThat(failures.get(0).get("probe").asString()).isEqualTo("order_delivery_change");
  }
}
