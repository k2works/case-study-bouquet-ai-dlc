package bouquet.staffweb;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u6")
@DisplayName("届け日の変更と取り消しの操作の種類（BR39.1、NFR3.34）")
class OrderChangeOperationKindTest {
  @Test
  @DisplayName("操作の記録の画面に、届け日の変更と取り消しの種類の名前を示す")
  void registersOperationKinds() {
    var database = TestDatabase.migrated();
    try (var app = TestApp.web(database.app(), new TestClock("2026-04-01T00:15:00Z"))) {
      var kinds = app.get(StaffWebRegistry.class).operationKinds();

      assertThat(kinds)
          .contains(
              new StaffWebRegistry.OperationKind("order.delivery-date-changed", "届け日を変更"),
              new StaffWebRegistry.OperationKind("order.cancelled", "注文を取り消し"));
    }
  }
}
