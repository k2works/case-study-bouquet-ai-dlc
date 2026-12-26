package bouquet.staffweb;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.testing.Fixtures;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import bouquet.testing.TestLog;
import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@Tag("u5")
@DisplayName("受注が足す、今日の作業の知らせとメニュー（AC1.6.3、BR34.3、K10、K11）")
class OrderNoticesTest {
  @TempDir private Path directory;

  private final TestDatabase database = TestDatabase.separateContainer();

  @Test
  @DisplayName("店の連絡先が未登録なら知らせが出て、登録すれば消える。メニューに「受注」「得意先」が入る")
  void noticeAndMenu() {
    var owner = database.asOwner();
    try (var app =
        TestApp.web(
            database.app(),
            new TestClock("2026-04-01T00:15:00Z"),
            "bouquet.log-directory=" + directory)) {
      Fixtures.clearBusinessData(owner);
      var work = app.get(TodayWork.class);

      var section = work.read(OrderNotices.KIND);

      assertThat(section.failed()).isFalse();
      assertThat(section.notices()).hasSize(1);
      assertThat(section.notices().getFirst().title()).contains("店の連絡先");
      assertThat(section.order()).isEqualTo(50);
      assertThat(work.readAll().sections())
          .extracting(TodayWork.Section::kind)
          .endsWith(OrderNotices.KIND, ShipmentNotices.KIND);

      owner
          .sql(
              "INSERT INTO shop_contact (contact_key, phone_number, reception_hours, version, updated_by,"
                  + " updated_at) VALUES ('shop','03-0000-0000', '10 時から 18 時', 1, 'x', now())")
          .update();
      assertThat(work.read(OrderNotices.KIND).notices()).isEmpty();

      var menu = app.get(StaffWebRegistry.class).menuFor(false);
      assertThat(menu).extracting(StaffWebRegistry.MenuItem::label).contains("受注", "得意先");
    }
  }

  @Test
  @DisplayName("店の連絡先を読めなくても、ほかの知らせは出て、todo.source-failed（種類 shop-contact）が残る")
  void failureIsIsolated() throws IOException {
    var owner = database.asOwner();
    try (var app =
        TestApp.web(
            database.app(),
            new TestClock("2026-04-01T00:15:00Z"),
            "bouquet.log-directory=" + directory)) {
      Fixtures.clearBusinessData(owner);
      owner.sql("ALTER TABLE shop_contact RENAME TO shop_contact_away").update();
      try {
        var sections = app.get(TodayWork.class).readAll().sections();
        assertThat(sections)
            .filteredOn(section -> section.kind().equals(OrderNotices.KIND))
            .singleElement()
            .satisfies(section -> assertThat(section.failed()).isTrue());
        assertThat(sections).filteredOn(section -> !section.failed()).isNotEmpty();
      } finally {
        owner.sql("ALTER TABLE shop_contact_away RENAME TO shop_contact").update();
      }
    }

    var failures = TestLog.read(directory).events("todo.source-failed");
    assertThat(failures)
        .anySatisfy(event -> assertThat(event.get("kind").asString()).isEqualTo("shop-contact"));
  }
}
