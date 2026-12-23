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

@Tag("u4")
@DisplayName("動いているかの確かめに発注の表を含める（NFR10.15、NFR6.4、NFR7.14）")
class PurchaseHealthTest {
  @TempDir private Path directory;

  private final TestDatabase database = TestDatabase.separateContainer();

  @Test
  @DisplayName("発注の表か数え場所の表が欠けると、準備できていないと答え、どの読み取りかを記録に残す")
  void failsWhenAU4TableIsMissing() throws IOException {
    var owner = database.asOwner();
    try (var app =
        TestApp.web(
            database.app(),
            new TestClock("2026-04-01T00:15:00Z"),
            "bouquet.log-directory=" + directory)) {
      var browser = new WebClient(app.port());
      assertThat(browser.get("/health/ready").body()).isEqualTo("UP");

      owner.sql("ALTER TABLE purchase_order RENAME TO purchase_order_away").update();
      assertThat(browser.get("/health/ready").statusCode()).isEqualTo(503);
      owner.sql("ALTER TABLE purchase_order_away RENAME TO purchase_order").update();
      assertThat(browser.get("/health/ready").body()).isEqualTo("UP");

      owner.sql("ALTER TABLE purchase_number_counter RENAME TO counter_away").update();
      assertThat(browser.get("/health/ready").statusCode()).isEqualTo(503);
      owner.sql("ALTER TABLE counter_away RENAME TO purchase_number_counter").update();
      assertThat(browser.get("/health/ready").body()).isEqualTo("UP");
    }

    var failures = TestLog.read(directory).events("health.failed");
    assertThat(failures).hasSize(2);
    assertThat(failures.get(0).get("probe").asString()).isEqualTo("purchase_order");
    assertThat(failures.get(1).get("probe").asString()).isEqualTo("purchase_number_counter");
  }
}
