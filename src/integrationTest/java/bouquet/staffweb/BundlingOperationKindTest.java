package bouquet.staffweb;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u7")
@DisplayName("結束と出荷の操作の種類（BR44.1、NFR10.33、NFR4.14）")
class BundlingOperationKindTest {
  @Test
  @DisplayName("操作の記録の画面に、結束、出荷、出荷できずの種類の名前を示す")
  void registersOperationKinds() {
    var database = TestDatabase.migrated();
    try (var app = TestApp.web(database.app(), new TestClock("2026-04-01T00:15:00Z"))) {
      var kinds = app.get(StaffWebRegistry.class).operationKinds();

      assertThat(kinds)
          .contains(
              new StaffWebRegistry.OperationKind("order.bundled", "結束済みにした"),
              new StaffWebRegistry.OperationKind("order.shipped", "出荷済みにした"),
              new StaffWebRegistry.OperationKind("order.could-not-ship", "出荷できずにした"));
    }
  }
}
