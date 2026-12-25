package bouquet.ordering;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.shared.Actor;
import bouquet.testing.Fixtures;
import bouquet.testing.TestDatabase;
import bouquet.testing.TestLog;
import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@Tag("u6")
@DisplayName("届け日の変更と取り消しの開発者の記録（NFR10.24 から NFR10.28、NFR3.34）")
class DeliveryChangeLogTest {
  private static final String SECRET = "ひみつの届け先 花子";

  @TempDir private Path logs;

  @Test
  @DisplayName("確かめ、変更、取り消し、断りの出来事が出て、氏名、住所、単品の名前は出ない")
  void writesEventsWithoutPersonalData() throws IOException {
    var orders = new OrderCase(TestDatabase.migrated(), "bouquet.log-directory=" + logs);
    try {
      orders.clear();
      orders.item("BA001", 10);
      orders.product("PR1", "BA001");
      Fixtures.staff(orders.owner(), "sato", "佐藤", false);
      var ordering = orders.app.get(Ordering.class);
      var staff = Actor.staff("sato", false);
      var request =
          new OrderRequest(
              UUID.randomUUID().toString(),
              "PR1",
              LocalDate.parse("2026-04-06"),
              SECRET,
              "東京都千代田区 1-1",
              "03-1234-5678",
              "贈り主 太郎",
              "おめでとう");
      var order = ordering.confirmOrder(orders.customer(), request).value().order();

      ordering
          .checkDeliveryChange(staff, order.orderNumber(), LocalDate.parse("2026-04-07"))
          .value();
      var changed =
          ordering
              .changeDeliveryDate(
                  staff, order.orderNumber(), LocalDate.parse("2026-04-07"), order.version())
              .value();
      ordering.changeDeliveryDate(
          staff, order.orderNumber(), LocalDate.parse("2026-04-08"), order.version());
      ordering.cancelOrder(staff, order.orderNumber(), changed.version()).value();
    } finally {
      orders.close();
    }

    var log = TestLog.read(logs);
    var checked = log.events("order.delivery-change-checked").getFirst();
    assertThat(checked.get("orderNumber").asString()).isEqualTo("O000001");
    assertThat(checked.get("staffId").asString()).isEqualTo("sato");
    assertThat(checked.get("outcome").asString()).isEqualTo("changeable");
    assertThat(checked.get("nearCount").asLong()).isZero();
    assertThat(checked.has("millis")).isTrue();
    assertThat(checked.has("waitMillis")).isTrue();
    var changedEvent = log.events("order.delivery-changed").getFirst();
    assertThat(changedEvent.get("staffId").asString()).isEqualTo("sato");
    assertThat(changedEvent.has("millis")).isTrue();
    assertThat(changedEvent.has("waitMillis")).isTrue();
    assertThat(changedEvent.has("txMillis")).isTrue();
    assertThat(changedEvent.get("millis").asLong())
        .isGreaterThanOrEqualTo(
            changedEvent.get("waitMillis").asLong() + changedEvent.get("txMillis").asLong());
    var cancelled = log.events("order.cancel-completed");
    assertThat(cancelled).hasSize(1);
    assertThat(cancelled.getFirst().has("waitMillis")).isTrue();
    assertThat(cancelled.getFirst().has("txMillis")).isTrue();
    var rejected = log.events("order.change-rejected").getFirst();
    assertThat(rejected.get("reason").asString()).isEqualTo("changed-by-other");
    assertThat(rejected.get("operation").asString()).isEqualTo("change");
    assertThat(log.text())
        .doesNotContain(SECRET)
        .doesNotContain("東京都千代田区")
        .doesNotContain("花 BA001");
  }
}
