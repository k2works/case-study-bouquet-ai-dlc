package bouquet.stockplanning;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.shared.Actor;
import bouquet.stockplanning.calculation.DayForecast;
import bouquet.testing.Fixtures;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u1")
@DisplayName("確認用のデータ（BR6、AC3.2.1）")
class CheckDataTest {
  private static final Actor COMMAND = Actor.system("check-data");
  private static final LocalDate TODAY = LocalDate.of(2026, 4, 1);

  private static TestDatabase database;
  private static TestApp app;
  private static CheckData checkData;
  private static StockPlanning planning;

  @BeforeAll
  static void start() {
    database = TestDatabase.migrated();
    app = TestApp.withoutWeb(database.owner(), new TestClock("2026-04-01T00:15:00Z"));
    checkData = app.get(CheckData.class);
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
    Fixtures.item(database.asOwner(), "KA001", 5);
  }

  @Test
  @DisplayName("入れると、保存した値からの在庫予定が、もとの資料の表とすべて一致する")
  void reproducesSourceTable() {
    var counts = checkData.add(COMMAND, "BA001", TODAY).value();

    assertThat(counts).isEqualTo(new CheckDataCounts(1, 6, 4));
    var forecast = forecast("BA001");
    assertThat(forecast.containsCheckData()).isTrue();
    assertThat(forecast.days().stream().map(CheckDataTest::lineOf))
        .containsExactly(
            "4/1 300 50 [3/31=130 4/1=300] 0 0",
            "4/2 200 80 [3/31=50 4/1=300 4/2=200] 0 0",
            "4/3 200 20 [4/1=300 4/2=200 4/3=200] 30 0",
            "4/4 0 400 [4/2=100 4/3=200] 0 0",
            "4/5 0 170 [4/3=130] 0 0",
            "4/6 100 40 [4/6=100] 90 0");
  }

  @Test
  @DisplayName("もう一度入れると入れ替わり、消すと増減の記録もなくなる。ほかの単品には触らない")
  void replacesAndRemoves() {
    checkData.add(COMMAND, "KA001", TODAY);
    checkData.add(COMMAND, "BA001", TODAY);
    checkData.add(COMMAND, "BA001", TODAY);
    assertThat(planning.getItemCounts("BA001")).isEqualTo(new ItemCounts(180, 6, 4));

    assertThat(checkData.remove(COMMAND, "BA001").value()).isEqualTo(new CheckDataCounts(1, 6, 4));

    assertThat(planning.getItemCounts("BA001")).isEqualTo(new ItemCounts(0, 0, 0));
    assertThat(planning.getItemCounts("KA001")).isEqualTo(new ItemCounts(180, 6, 4));
    assertThat(
            database
                .asOwner()
                .sql("SELECT count(*) FROM stock_change")
                .query(Integer.class)
                .single())
        .isEqualTo(1);
    assertThat(checkData.remove(COMMAND, "BA001").value()).isEqualTo(new CheckDataCounts(0, 0, 0));
  }

  @Test
  @DisplayName("本物の入荷分、使用予定、入荷予定が 1 つでもあれば、断って何も変えない")
  void neverMixesWithRealData() {
    planning.putPlannedUses("O1", TODAY.minusDays(9), List.of(new ItemQuantity("BA001", 1)));
    assertRefused("BA001");
    planning.removePlannedUses("O1");

    planning.putPlannedArrival(new PlannedArrival("P1", "BA001", TODAY.minusDays(9), 1));
    assertRefused("BA001");
    planning.removePlannedArrival("P1");

    planning.receiveLot(COMMAND, new NewLot("BA001", TODAY, 1, StockLot.Origin.INITIAL, null));
    assertRefused("BA001");
  }

  @Test
  @DisplayName("ない単品と、明日以降の基準の日は断る")
  void rejectsWrongTarget() {
    assertThat(checkData.add(COMMAND, "NONE", TODAY).refusal().reason()).isEqualTo("not-found");
    assertThat(checkData.remove(COMMAND, "NONE").refusal().reason()).isEqualTo("not-found");
    assertThat(checkData.add(COMMAND, "BA001", TODAY.plusDays(1)).refusal().reason())
        .isEqualTo("invalid-input");
    assertThat(checkData.add(COMMAND, "BA001", TODAY.minusDays(1)).isDone()).isTrue();
  }

  @Test
  @DisplayName("日数が 3 でないか、基準の日が今日でなければ、表と一致しない理由を返す")
  void explainsDifferences() {
    assertThat(checkData.differencesFromSource("BA001", TODAY)).isEmpty();
    assertThat(checkData.differencesFromSource("KA001", TODAY.minusDays(1)))
        .containsExactly(
            "品質維持可能日数が 3日ではなく 5日のため、もとの資料の表とは一致しません。", "基準の日が今日ではないため、もとの資料の表とは一致しません。");
  }

  private static void assertRefused(String itemCode) {
    var before = planning.getItemCounts(itemCode);
    assertThat(checkData.add(COMMAND, itemCode, TODAY).refusal().reason())
        .isEqualTo(CheckData.REAL_DATA_EXISTS);
    assertThat(planning.getItemCounts(itemCode)).isEqualTo(before);
  }

  private static ItemForecast forecast(String itemCode) {
    return planning.getForecast(List.of(itemCode), TODAY, 6).value().getFirst();
  }

  private static String lineOf(DayForecast day) {
    var lots =
        day.lots().stream()
            .map(lot -> dateOf(lot.arrivalDate()) + "=" + lot.remaining())
            .collect(Collectors.joining(" ", "[", "]"));
    return "%s %d %d %s %d %d"
        .formatted(
            dateOf(day.date()), day.arrivals(), day.uses(), lots, day.wasted(), day.shortage());
  }

  private static String dateOf(LocalDate date) {
    return date.getMonthValue() + "/" + date.getDayOfMonth();
  }
}
