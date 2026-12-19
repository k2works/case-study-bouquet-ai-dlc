package bouquet.stockplanning;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.catalog.Catalog;
import bouquet.catalog.ItemInput;
import bouquet.shared.Actor;
import bouquet.shared.FieldError;
import bouquet.shared.Result;
import bouquet.shared.database.Transactions;
import bouquet.stockplanning.StockLot.Origin;
import bouquet.stockplanning.calculation.DayForecast;
import bouquet.stockplanning.calculation.DayForecast.Remaining;
import bouquet.testing.Fixtures;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import bouquet.testing.Together;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u1")
@DisplayName("入荷分、使用予定、入荷予定と、日別の在庫予定（US3.2、BR4、BR5、NFR1.3、NFR7.2）")
class StockPlanningTest {
  private static final Actor SATO = Actor.staff("sato", true);
  private static final LocalDate TODAY = LocalDate.of(2026, 4, 1);
  private static final List<String> QUERIES = new CopyOnWriteArrayList<>();

  private static TestDatabase database;
  private static TestApp app;
  private static StockPlanning planning;

  @BeforeAll
  static void start() {
    database = TestDatabase.migrated();
    app = TestApp.recordingQueries(database.app(), new TestClock("2026-04-01T00:15:00Z"), QUERIES);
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

  // ---- 入荷分 ----

  @Test
  @DisplayName("入荷分を足すと、期限を決め、増減の記録を 1 件残し、単品に使われた印が付く")
  void receivesLot() {
    var lot = planning.receiveLot(SATO, purchased("BA001", TODAY, 100)).value();

    assertThat(lot.expiryDate()).isEqualTo(TODAY.plusDays(3));
    assertThat(List.of(lot.receivedQuantity(), lot.remainingQuantity(), lot.version()))
        .containsExactly(100, 100, 1);
    assertThat(changesOf(lot)).containsExactly("received 0 100 100 2026-04-01 sato");
    assertThat(app.get(Catalog.class).findItem("BA001").orElseThrow().isUsed()).isTrue();

    var initial =
        planning
            .receiveLot(Actor.system("test"), new NewLot("BA001", TODAY, 5, Origin.INITIAL, null))
            .value();
    assertThat(changesOf(initial)).containsExactly("initial 0 5 5 2026-04-01 null");
  }

  @Test
  @DisplayName("明日以降の入荷日、0 本、ない単品、出どころに合わない発注番号は断り、何も残さない")
  void rejectsWrongLot() {
    assertThat(reasonOf(planning.receiveLot(SATO, purchased("BA001", TODAY.plusDays(1), 1))))
        .isEqualTo(StockPlanning.FUTURE_ARRIVAL_DATE);
    assertThat(fieldsOf(planning.receiveLot(SATO, purchased("BA001", TODAY, 0))))
        .containsExactly("quantity");
    assertThat(fieldsOf(planning.receiveLot(SATO, purchased("NONE", TODAY, 1))))
        .containsExactly("itemCode");
    assertThat(
            fieldsOf(
                planning.receiveLot(SATO, new NewLot("BA001", TODAY, 1, Origin.PURCHASE, null))))
        .containsExactly("purchaseNumber");
    assertThat(
            fieldsOf(
                planning.receiveLot(SATO, new NewLot("BA001", TODAY, 1, Origin.INITIAL, "P1"))))
        .containsExactly("purchaseNumber");
    assertThat(planning.getItemCounts("BA001")).isEqualTo(new ItemCounts(0, 0, 0));
  }

  @Test
  @DisplayName("単品の日数を変えても、入荷済みの分の期限は変わらない（BR2.7）")
  void keepsExpiryOfReceivedLot() {
    planning.receiveLot(SATO, purchased("BA001", TODAY, 100));
    app.get(Catalog.class)
        .changeItem(SATO, "BA001", 1, new ItemInput("バラ 赤", "S1", 5, 2, 100))
        .value();

    assertThat(forecast("BA001", 6).days())
        .filteredOn(day -> day.wasted() > 0)
        .extracting(DayForecast::date)
        .containsExactly(TODAY.plusDays(3));
  }

  // ---- 予定 ----

  @Test
  @DisplayName("使用予定と入荷予定は番号ごとに全部置き換わり、消すと計算から外れる（AC3.2.2）")
  void replacesPlans() {
    put("O1", use("BA001", 10), use("KA001", 5));
    put("O1", use("BA001", 8));
    put("O2", use("BA001", 2));
    planning.putPlannedArrival(new PlannedArrival("P1", "BA001", TODAY, 30));
    planning.putPlannedArrival(new PlannedArrival("P1", "BA001", TODAY, 20));

    assertThat(firstDay("BA001"))
        .isEqualTo(new DayForecast(TODAY, 20, 10, List.of(new Remaining(TODAY, 10)), 0, 0));
    assertThat(firstDay("KA001").uses()).isZero();
    assertThat(planning.getItemCounts("BA001")).isEqualTo(new ItemCounts(0, 2, 1));

    assertThat(planning.removePlannedUses("O1").value()).isEqualTo(1);
    assertThat(planning.removePlannedUses("NONE").value()).isZero();
    planning.removePlannedArrival("P1");
    assertThat(planning.removePlannedArrival("P1").isDone()).isTrue();
    assertThat(firstDay("BA001")).isEqualTo(new DayForecast(TODAY, 0, 2, List.of(), 0, 2));
  }

  @Test
  @DisplayName("0 本、ない単品、同じ単品の 2 行があれば、前の予定を残したまま断る")
  void rejectsWrongPlans() {
    put("O1", use("BA001", 10));
    planning.putPlannedArrival(new PlannedArrival("P1", "BA001", TODAY, 30));

    for (var uses :
        List.of(
            List.of(use("BA001", 0)),
            List.of(use("NONE", 1)),
            List.of(use("BA001", 1), use("BA001", 2)))) {
      assertThat(reasonOf(planning.putPlannedUses("O1", TODAY, uses))).isEqualTo("invalid-input");
    }
    assertThat(reasonOf(planning.putPlannedArrival(new PlannedArrival("P1", "BA001", TODAY, 0))))
        .isEqualTo("invalid-input");
    assertThat(reasonOf(planning.putPlannedArrival(new PlannedArrival("P1", "NONE", TODAY, 1))))
        .isEqualTo("invalid-input");

    assertThat(List.of(firstDay("BA001").uses(), firstDay("BA001").arrivals()))
        .containsExactly(10, 30);
  }

  @Test
  @DisplayName("逆の順に並べた 2 種類の予定を同時に届けても、止まり合わずに全部が終わる")
  void ordersLocksByItemCode() {
    var results =
        Together.run(
            12,
            i ->
                planning
                    .putPlannedUses(
                        "O" + i,
                        TODAY,
                        i % 2 == 0
                            ? List.of(use("BA001", 1), use("KA001", 1))
                            : List.of(use("KA001", 1), use("BA001", 1)))
                    .value());

    assertThat(results).containsOnly(2);
    assertThat(List.of(firstDay("BA001").uses(), firstDay("KA001").uses())).containsExactly(12, 12);
  }

  // ---- 在庫予定 ----

  @Test
  @DisplayName("全部の単品でも、単品の数によらず 4 回の問い合わせで読む（NFR1.3）")
  void readsWithFourQueries() {
    Fixtures.item(database.asOwner(), "YU001", 7);
    QUERIES.clear();

    var forecasts = planning.getForecast(null, TODAY, 90).value();

    assertThat(forecasts)
        .extracting(one -> one.item().itemCode())
        .containsExactly("BA001", "KA001", "YU001");
    assertThat(QUERIES)
        .containsExactlyInAnyOrder(
            "catalog.readItems",
            "stockplanning.readRemainingLots",
            "stockplanning.readUses",
            "stockplanning.readArrivals");
  }

  @Test
  @DisplayName("変えるまとまりの中から読むと、まだ確定していない予定も含める")
  void readsInsideLargerWork() {
    Result<Integer> result =
        app.get(Transactions.class)
            .runChangingStock(
                SATO,
                () -> {
                  put("O1", use("BA001", 7));
                  return Result.done(firstDay("BA001").uses());
                });

    assertThat(result.value()).isEqualTo(7);
  }

  @Test
  @DisplayName("期限を過ぎた残りを分けて数え、ない単品は含めない")
  void countsExpiredLots() {
    planning.receiveLot(SATO, purchased("BA001", TODAY.minusDays(4), 20));

    var forecast = forecast("BA001", 1);

    assertThat(forecast.expiredUnrecorded()).isEqualTo(20);
    assertThat(forecast.days().getFirst().lots()).isEmpty();
    assertThat(forecast.containsCheckData()).isFalse();
    assertThat(planning.getForecast(List.of("NONE"), TODAY, 1).value()).isEmpty();
  }

  @Test
  @DisplayName("見られるのは、今日から 365 日後までに始まる、1 から 90 日分だけ")
  void limitsRange() {
    assertThat(fieldsOf(planning.getForecast(null, TODAY.minusDays(1), 1))).containsExactly("from");
    assertThat(fieldsOf(planning.getForecast(null, TODAY.plusDays(366), 1)))
        .containsExactly("from");
    assertThat(fieldsOf(planning.getForecast(null, TODAY, 0))).containsExactly("days");
    assertThat(fieldsOf(planning.getForecast(null, TODAY, 91))).containsExactly("days");
    var last = planning.getForecast(List.of("BA001"), TODAY.plusDays(365), 90).value().getFirst();
    assertThat(last.days()).hasSize(90);
    assertThat(last.days().getFirst().date()).isEqualTo(TODAY.plusDays(365));
  }

  private static NewLot purchased(String itemCode, LocalDate arrivalDate, int quantity) {
    return new NewLot(itemCode, arrivalDate, quantity, Origin.PURCHASE, "P-LOT");
  }

  private static ItemQuantity use(String itemCode, int quantity) {
    return new ItemQuantity(itemCode, quantity);
  }

  private static void put(String orderNumber, ItemQuantity... uses) {
    planning.putPlannedUses(orderNumber, TODAY, List.of(uses)).value();
  }

  private static ItemForecast forecast(String itemCode, int days) {
    return planning.getForecast(List.of(itemCode), TODAY, days).value().getFirst();
  }

  private static DayForecast firstDay(String itemCode) {
    return forecast(itemCode, 1).days().getFirst();
  }

  private static String reasonOf(Result<?> result) {
    return result.refusal().reason();
  }

  private static List<String> fieldsOf(Result<?> result) {
    return result.refusal().fieldErrors().stream().map(FieldError::field).toList();
  }

  private static List<String> changesOf(StockLot lot) {
    return database
        .asOwner()
        .sql(
            """
            SELECT concat_ws(' ', kind, quantity_before, quantity, quantity_after, business_date,
                             coalesce(staff_id, 'null'))
            FROM stock_change WHERE lot_id = :id
            """)
        .param("id", lot.lotId())
        .query(String.class)
        .list();
  }
}
