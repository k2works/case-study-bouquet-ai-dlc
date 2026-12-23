package bouquet.stockplanning;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.catalog.CatalogKind;
import bouquet.catalog.CatalogStatus;
import bouquet.shared.Actor;
import bouquet.testing.Fixtures;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u2")
@DisplayName("停止の小窓に示す、在庫、出荷前の受注、入荷前の発注の数（AC1.4.2、BR8.4、K5）")
class ItemCountsTest {
  private static final Actor SATO = Actor.staff("sato", true);

  private static TestDatabase database;
  private static TestApp app;
  private static StockPlanning planning;

  @BeforeAll
  static void start() {
    database = TestDatabase.migrated();
    // 確認用のデータを消せるのは、表の持ち主だけ。
    app = TestApp.withoutWeb(database.owner(), new TestClock("2026-04-20T00:15:00Z"));
    planning = app.get(StockPlanning.class);
  }

  @AfterAll
  static void stop() {
    app.close();
  }

  @BeforeEach
  void prepare() {
    Fixtures.clearBusinessData(database.asOwner());
    Fixtures.item(database.asOwner(), "BA001", 3);
    Fixtures.item(database.asOwner(), "KA001", 3);
  }

  @Test
  @DisplayName("確認用のデータで、出荷日や予定日を過ぎても残っているものも数え、ほかの単品は含めない")
  void countsEverythingLeft() {
    var data = app.get(CheckData.class);
    data.add(Actor.system("check-data"), "BA001", LocalDate.parse("2026-04-01")).value();
    data.add(Actor.system("check-data"), "KA001", LocalDate.parse("2026-04-20")).value();

    assertThat(planning.getItemCounts("BA001")).isEqualTo(new ItemCounts(180, 6, 4));

    data.remove(Actor.system("check-data"), "KA001").value();
    assertThat(planning.getItemCounts("BA001")).isEqualTo(new ItemCounts(180, 6, 4));
    assertThat(planning.getItemCounts("KA001")).isEqualTo(new ItemCounts(0, 0, 0));
  }

  @Test
  @DisplayName("1 件の受注と発注は、何本でも 1 件と数える")
  void countsByNumber() {
    var day = LocalDate.parse("2026-04-21");
    planning
        .putPlannedUses(
            "J-1", day, List.of(new ItemQuantity("BA001", 400), new ItemQuantity("KA001", 1)))
        .value();
    planning.putPlannedUses("J-2", day, List.of(new ItemQuantity("BA001", 1))).value();
    planning.putPlannedArrival(new PlannedArrival("H-1", "BA001", day, 500)).value();

    assertThat(planning.getItemCounts("BA001")).isEqualTo(new ItemCounts(0, 2, 1));
  }

  @Test
  @DisplayName("単品を停止しても、在庫と予定は変わらず、そのまま使える（BR8.6）")
  void keepsPlansAfterStop() {
    app.get(CheckData.class)
        .add(Actor.system("check-data"), "BA001", LocalDate.parse("2026-04-20"))
        .value();

    app.get(CatalogStatus.class).setActive(SATO, CatalogKind.ITEM, "BA001", 1, false).value();

    assertThat(planning.getItemCounts("BA001")).isEqualTo(new ItemCounts(180, 6, 4));
    planning
        .putPlannedUses("J-1", LocalDate.parse("2026-04-21"), List.of(new ItemQuantity("BA001", 2)))
        .value();
    assertThat(planning.getItemCounts("BA001").openOrders()).isEqualTo(7);
  }
}
