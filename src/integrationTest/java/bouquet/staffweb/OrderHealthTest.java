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

@Tag("u5")
@DisplayName("動いているかの確かめに得意先、受注、注文番号の連番を含める（NFR10.22、NFR6.1、NFR7.14）")
class OrderHealthTest {
  @TempDir private Path directory;

  private final TestDatabase database = TestDatabase.separateContainer();

  @Test
  @DisplayName("得意先、受注、連番のどれが欠けても準備できていないと答え、どの読み取りかを記録に残す。連番は進めない")
  void failsWhenAU5TableIsMissing() throws IOException {
    var owner = database.asOwner();
    try (var app =
        TestApp.web(
            database.app(),
            new TestClock("2026-04-01T00:15:00Z"),
            "bouquet.log-directory=" + directory)) {
      var browser = new WebClient(app.port());
      for (var i = 0; i < 3; i++) {
        assertThat(browser.get("/health/ready").body()).isEqualTo("UP");
      }
      assertThat(owner.sql("SELECT nextval('order_number_seq')").query(Long.class).single())
          .as("確かめは連番を進めない")
          .isEqualTo(1L);

      owner.sql("ALTER TABLE customer RENAME TO customer_away").update();
      assertThat(browser.get("/health/ready").statusCode()).isEqualTo(503);
      owner.sql("ALTER TABLE customer_away RENAME TO customer").update();

      owner.sql("ALTER TABLE shop_order RENAME TO shop_order_away").update();
      assertThat(browser.get("/health/ready").statusCode()).isEqualTo(503);
      owner.sql("ALTER TABLE shop_order_away RENAME TO shop_order").update();

      owner.sql("ALTER SEQUENCE order_number_seq RENAME TO order_number_away").update();
      assertThat(browser.get("/health/ready").statusCode()).isEqualTo(503);
      owner.sql("ALTER SEQUENCE order_number_away RENAME TO order_number_seq").update();
      assertThat(browser.get("/health/ready").body()).isEqualTo("UP");
    }

    var failures = TestLog.read(directory).events("health.failed");
    assertThat(failures).hasSize(3);
    assertThat(failures.get(0).get("probe").asString()).isEqualTo("customer");
    assertThat(failures.get(1).get("probe").asString()).isEqualTo("shop_order");
    assertThat(failures.get(2).get("probe").asString()).isEqualTo("order_number_seq");
  }
}
