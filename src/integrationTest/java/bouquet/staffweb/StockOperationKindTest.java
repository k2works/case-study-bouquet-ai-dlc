package bouquet.staffweb;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.shared.Actor;
import bouquet.stockplanning.NewLot;
import bouquet.stockplanning.StockLot.Origin;
import bouquet.stockplanning.StockPlanning;
import bouquet.testing.Fixtures;
import bouquet.testing.Staff;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import bouquet.testing.TestLog;
import bouquet.testing.WebClient;
import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@Tag("u3")
@DisplayName("操作の種類と、動作の記録の出来事（NFR4.8、NFR10.10、NFR10.11、BR20.1）")
class StockOperationKindTest {
  private static final Actor SATO = Actor.staff("sato", true);

  @TempDir private Path directory;

  @Test
  @DisplayName("廃棄、修正、使い始めの登録の種類の名前を、操作の記録の画面に示す")
  void registersOperationKinds() {
    var database = TestDatabase.migrated();
    try (var app = TestApp.web(database.app(), new TestClock("2026-04-01T00:15:00Z"))) {
      var kinds = app.get(StaffWebRegistry.class).operationKinds();

      assertThat(kinds)
          .contains(
              new StaffWebRegistry.OperationKind("stock.initial-registered", "使い始めの在庫を登録"),
              new StaffWebRegistry.OperationKind("stock.disposed", "廃棄を記録"),
              new StaffWebRegistry.OperationKind("stock.corrected", "在庫数を修正"));
    }
  }

  @Test
  @DisplayName("今日の作業の知らせが失敗したときは、todo.source-failed に種類と原因だけを残す")
  void logsFailedNoticeSource() throws IOException {
    var database = TestDatabase.migrated();
    try (var app =
        TestApp.web(
            database.app(),
            new TestClock("2026-04-01T00:15:00Z"),
            "bouquet.log-directory=" + directory)) {
      var work = app.get(TodayWork.class);
      work.registerNoticeSource(
          "壊れた種類",
          90,
          () -> {
            throw new IllegalStateException("田中さんの電話 090-1234-5678");
          });

      var section = work.readAll().sections().getLast();

      assertThat(section.failed()).isTrue();
    }

    var failed = TestLog.read(directory).last("todo.source-failed");
    assertThat(failed.get("kind").asString()).isEqualTo("壊れた種類");
    assertThat(failed.get("cause").asString()).isEqualTo("IllegalStateException");
    assertThat(failed.toString()).doesNotContain("田中").doesNotContain("090-1234");
  }

  @Test
  @DisplayName("断ったときは stock.rejected に操作と理由だけを残し、二重の送信は stock.duplicate-submission に残す。個人の情報は出さない")
  void logsRejectionAndDuplicate() throws IOException {
    var database = TestDatabase.migrated();
    Fixtures.clearBusinessData(database.asOwner());
    Fixtures.item(database.asOwner(), "BA001", 3);
    try (var app =
        TestApp.web(
            database.app(),
            new TestClock("2026-04-01T00:15:00Z"),
            "bouquet.log-directory=" + directory)) {
      Staff.createSatoWithPassword(app);
      var planning = app.get(StockPlanning.class);
      var lot =
          planning
              .receiveLot(
                  SATO, new NewLot("BA001", LocalDate.of(2026, 3, 29), 90, Origin.PURCHASE, "P-1"))
              .value();
      var browser = new WebClient(app.port());
      browser.logIn(Staff.SATO, Staff.PASSWORD);
      browser.get("/lots/" + lot.lotId() + "/dispose?quantity=5");
      browser.post(
          "/lots/" + lot.lotId() + "/dispose", "quantity", "500", "version", "1", "key", "once-A");
      browser.post(
          "/lots/" + lot.lotId() + "/dispose", "quantity", "5", "version", "1", "key", "twice-B");
      browser.post(
          "/lots/" + lot.lotId() + "/dispose", "quantity", "5", "version", "1", "key", "twice-B");
    }

    var log = TestLog.read(directory);
    var rejected = log.last("stock.rejected");
    assertThat(rejected.get("operation").asString()).isEqualTo("stock.disposed");
    assertThat(rejected.get("reason").asString()).isEqualTo("invalid-input");
    var duplicate = log.last("stock.duplicate-submission");
    assertThat(duplicate.get("operation").asString()).isEqualTo("stock.disposed");
    assertThat(log.text()).doesNotContain("佐藤").doesNotContain("twice-B");
  }
}
