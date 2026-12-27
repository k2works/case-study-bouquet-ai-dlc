package bouquet.staffweb;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u8")
@DisplayName("個人情報の消去、1 日 1 回の処理、戻す、休止の操作の種類（BR52.3、NFR10.42、NFR10.43）")
class PrivacyOperationKindTest {
  @Test
  @DisplayName("操作の記録の画面に、6 つの種類の名前を示す")
  void registersOperationKinds() {
    var database = TestDatabase.migrated();
    try (var app = TestApp.web(database.app(), new TestClock("2026-04-01T00:15:00Z"))) {
      var kinds = app.get(StaffWebRegistry.class).operationKinds();

      assertThat(kinds)
          .contains(
              new StaffWebRegistry.OperationKind("customer.erasure-completed", "個人情報を消した"),
              new StaffWebRegistry.OperationKind(
                  "customer.erasure-declined", "出荷前の受注があるため、個人情報を消さなかった"),
              new StaffWebRegistry.OperationKind("system.daily-run", "1 日 1 回の処理"),
              new StaffWebRegistry.OperationKind("system.restored", "控えから戻した"),
              new StaffWebRegistry.OperationKind("system.service-suspended", "休止を始めた"),
              new StaffWebRegistry.OperationKind("system.service-resumed", "休止を終えた"));
    }
  }

  @Test
  @DisplayName("種類の名前に、氏名、メールアドレス、住所、電話番号、メッセージ、注文番号の語が入らない")
  void labelsCarryNoPersonalInformation() {
    var database = TestDatabase.migrated();
    try (var app = TestApp.web(database.app(), new TestClock("2026-04-01T00:15:00Z"))) {
      var privacyLabels =
          app.get(StaffWebRegistry.class).operationKinds().stream()
              .filter(kind ->
                  kind.kind().startsWith("customer.erasure") || kind.kind().startsWith("system."))
              .map(StaffWebRegistry.OperationKind::label)
              .toList();

      assertThat(privacyLabels).hasSize(6);
      assertThat(privacyLabels)
          .allSatisfy(
              label -> assertThat(label).doesNotContain("@", "氏名", "住所", "電話", "メッセージ", "O0"));
    }
  }
}
