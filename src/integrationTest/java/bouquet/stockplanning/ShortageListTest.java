package bouquet.stockplanning;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.shared.Refusal;
import bouquet.stockplanning.calculation.Shortage;
import bouquet.stockplanning.calculation.Wasted;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u3")
@DisplayName("不足の一覧と試算（K6、BR17.1 から BR17.5、NFR1.14）")
class ShortageListTest extends StockOperationCase {

  private static LocalDate april(int day) {
    return LocalDate.of(2026, 4, day);
  }

  private static void use(String order, LocalDate date, String item, int quantity) {
    planning.putPlannedUses(order, date, List.of(new ItemQuantity(item, quantity))).value();
  }

  private static List<Shortage> shortages(String... items) {
    return planning.listShortages(items.length == 0 ? null : List.of(items), TODAY, 14).value();
  }

  @Test
  @DisplayName("不足の日、本数、発注の最終日、間に合うかを返す。リードタイム 2 日で、今日が最終日なら間に合う")
  void listsShortagesWithDeadline() {
    purchased("BA001", TODAY, 100);
    use("J-1", april(3), "BA001", 150);

    assertThat(shortages())
        .containsExactly(new Shortage("BA001", april(3), 50, april(1), true, List.of()));
  }

  @Test
  @DisplayName("間に合わない不足には、その日にその単品を使う受注を、注文番号の順に付ける")
  void attachesOrdersToLateShortages() {
    purchased("BA001", TODAY, 100);
    use("J-2", april(2), "BA001", 80);
    use("J-1", april(2), "BA001", 70);
    use("J-9", april(2), "KA001", 5);
    use("J-3", april(5), "BA001", 1);

    var found = shortages("BA001");

    assertThat(found.getFirst())
        .isEqualTo(
            new Shortage(
                "BA001", april(2), 50, LocalDate.of(2026, 3, 31), false, List.of("J-1", "J-2")));
  }

  @Test
  @DisplayName("間に合わないものを先に、次に最終日の近い順に返す。単品を指定すれば、その単品だけ")
  void ordersLateFirst() {
    use("J-1", april(6), "BA001", 10);
    use("J-2", april(2), "KA001", 10);
    use("J-3", april(4), "BA001", 10);

    var found = shortages();

    assertThat(found)
        .extracting(one -> one.itemCode() + " " + one.date().getDayOfMonth() + " " + one.inTime())
        .containsExactly("KA001 2 false", "BA001 4 true", "BA001 6 true");
    assertThat(shortages("BA001")).extracting(Shortage::itemCode).containsOnly("BA001");
    assertThat(planning.listShortages(List.of("NONE"), TODAY, 14).value()).isEmpty();
    assertThat(planning.listShortages(List.of(), TODAY, 14).value()).isEmpty();
  }

  @Test
  @DisplayName("入荷予定で足りれば、不足の一覧から消える（BR17.3）")
  void disappearsWhenArrivalCovers() {
    use("J-1", april(4), "BA001", 100);
    assertThat(shortages()).hasSize(1);

    planning.putPlannedArrival(new PlannedArrival("P-1", "BA001", april(3), 100));

    assertThat(shortages()).isEmpty();
  }

  @Test
  @DisplayName("getForecast と同じ計算で、日ごとの不足の本数が一致する")
  void matchesForecast() {
    purchased("BA001", TODAY, 60);
    use("J-1", april(1), "BA001", 20);
    use("J-2", april(2), "BA001", 70);
    use("J-3", april(5), "BA001", 10);
    planning.putPlannedArrival(new PlannedArrival("P-1", "BA001", april(4), 30));

    var forecast = planning.getForecast(List.of("BA001"), TODAY, 14).value().getFirst().days();
    var expected =
        forecast.stream()
            .filter(day -> day.shortage() > 0)
            .map(day -> day.date() + ":" + day.shortage())
            .toList();

    assertThat(shortages("BA001").stream().map(one -> one.date() + ":" + one.quantity()).sorted())
        .containsExactlyElementsOf(expected);
  }

  @Test
  @DisplayName("日数は 1 から 90、始めの日は今日から 365 日後まで。外れたら断る")
  void validatesRange() {
    assertThat(fieldsOf(planning.listShortages(null, TODAY, 0))).containsExactly("days");
    assertThat(fieldsOf(planning.listShortages(null, TODAY, 91))).containsExactly("days");
    assertThat(fieldsOf(planning.listShortages(null, TODAY.minusDays(1), 14)))
        .containsExactly("from");
    assertThat(reasonOf(planning.simulate(List.of("BA001"), PlanChange.none(), TODAY, 91)))
        .isEqualTo(Refusal.INVALID_INPUT);
    assertThat(planning.listShortages(null, TODAY, 90).isDone()).isTrue();
  }

  // ---- 試算 ----

  private static SimulationResult simulate(PlanChange change, String item) {
    return planning.simulate(List.of(item), change, TODAY, 14).value().getFirst();
  }

  @Test
  @DisplayName("使用予定を足すと、後に不足が増え、前は変わらない。何も保存しない")
  void simulatesAddedUse() {
    purchased("BA001", TODAY, 100);
    use("J-1", april(2), "BA001", 60);
    var counts = countsOfEverything();

    var result =
        simulate(
            new PlanChange(
                List.of(new PlannedUse("J-NEW", "BA001", april(2), 90)),
                null,
                List.of(),
                List.of()),
            "BA001");

    assertThat(result.itemCode()).isEqualTo("BA001");
    assertThat(result.before().shortages()).isEmpty();
    assertThat(result.after().shortages()).extracting(Shortage::quantity).containsExactly(50);
    assertThat(countsOfEverything()).isEqualTo(counts);
    assertThat(operations()).isEmpty();
  }

  @Test
  @DisplayName("ある受注の使用予定を除くと、その分の不足が消える")
  void simulatesRemovedOrder() {
    purchased("BA001", TODAY, 100);
    use("J-1", april(2), "BA001", 70);
    use("J-2", april(2), "BA001", 70);

    var result = simulate(new PlanChange(List.of(), "J-2", List.of(), List.of()), "BA001");

    assertThat(result.before().shortages()).extracting(Shortage::quantity).containsExactly(40);
    assertThat(result.after().shortages()).isEmpty();
  }

  @Test
  @DisplayName("入荷予定を置き換えると不足が消え、除くと不足が生じる。置き換えで余りの廃棄の見込みも変わる")
  void simulatesArrivalChanges() {
    use("J-1", april(3), "BA001", 80);
    planning.putPlannedArrival(new PlannedArrival("P-1", "BA001", april(2), 80));

    var removed = simulate(new PlanChange(List.of(), null, List.of(), List.of("P-1")), "BA001");
    assertThat(removed.before().shortages()).isEmpty();
    assertThat(removed.after().shortages()).extracting(Shortage::quantity).containsExactly(80);

    var moved =
        simulate(
            new PlanChange(
                List.of(),
                null,
                List.of(new PlannedArrival("P-1", "BA001", april(2), 200)),
                List.of()),
            "BA001");
    assertThat(moved.after().shortages()).isEmpty();
    assertThat(moved.after().wasted()).containsExactly(new Wasted(april(5), 120));
    assertThat(moved.before().wasted()).isEmpty();
    assertThat(planning.getItemCounts("BA001").openPurchases()).isEqualTo(1);
  }

  @Test
  @DisplayName("試算の後は、実際に予定を置いたときの不足の一覧と一致する（同じ計算）")
  void matchesRealChange() {
    purchased("BA001", TODAY, 100);
    use("J-1", april(2), "BA001", 60);
    var change =
        new PlanChange(
            List.of(new PlannedUse("J-2", "BA001", april(2), 90)),
            null,
            List.of(new PlannedArrival("P-9", "BA001", april(4), 25)),
            List.of());

    var simulated = simulate(change, "BA001").after();
    planning.putPlannedUses("J-2", april(2), List.of(new ItemQuantity("BA001", 90))).value();
    planning.putPlannedArrival(new PlannedArrival("P-9", "BA001", april(4), 25));

    assertThat(simulated.shortages()).isEqualTo(shortages("BA001"));
    var real = planning.getForecast(List.of("BA001"), TODAY, 14).value().getFirst().days();
    assertThat(simulated.wasted())
        .isEqualTo(
            real.stream()
                .filter(day -> day.wasted() > 0)
                .map(day -> new Wasted(day.date(), day.wasted()))
                .toList());
  }

  @Test
  @DisplayName("何も変えない試算は、前と後が同じ。ない単品は含めない")
  void noChangeKeepsBeforeAndAfterEqual() {
    purchased("BA001", TODAY, 10);
    use("J-1", april(2), "BA001", 20);

    var result = simulate(PlanChange.none(), "BA001");

    assertThat(result.before()).isEqualTo(result.after());
    assertThat(planning.simulate(List.of("NONE"), PlanChange.none(), TODAY, 14).value()).isEmpty();
    assertThat(planning.simulate(List.of(), PlanChange.none(), TODAY, 14).value()).isEmpty();
  }

  private static List<Integer> countsOfEverything() {
    var owner = database.asOwner();
    return List.of(
        owner.sql("SELECT count(*) FROM planned_use").query(Integer.class).single(),
        owner.sql("SELECT count(*) FROM planned_arrival").query(Integer.class).single(),
        owner.sql("SELECT count(*) FROM stock_change").query(Integer.class).single(),
        owner
            .sql("SELECT coalesce(sum(remaining_quantity), 0) FROM stock_lot")
            .query(Integer.class)
            .single());
  }
}
