package com.example.bouquet.inventoryprojection.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.inventory.application.ArrivalPlanView;
import com.example.bouquet.inventory.application.ArrivalPlanView.Arrival;
import com.example.bouquet.inventory.application.Inventory;
import com.example.bouquet.inventory.application.StockView;
import com.example.bouquet.inventoryprojection.application.MaterialProjection.DayFigure;
import com.example.bouquet.inventoryprojection.application.MaterialProjection.LotFigure;
import com.example.bouquet.ordering.application.Demand;
import com.example.bouquet.ordering.application.Ordering;
import com.example.bouquet.productcatalog.application.MaterialView;
import com.example.bouquet.productcatalog.application.ProductCatalog;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u1")
@DisplayName("在庫推移の決まり")
class InventoryProjectionTest {

  private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-19T09:40:00+09:00");
  private static final OffsetDateTime MORNING = OffsetDateTime.parse("2026-12-19T08:50:00+09:00");

  private final List<MaterialView> materials = new ArrayList<>();
  private final List<StockView> stocks = new ArrayList<>();
  private final List<Demand> demand = new ArrayList<>();
  private final List<String> askedRanges = new ArrayList<>();
  private final List<ArrivalPlanView> plans = new ArrayList<>();
  private final InventoryProjection projection =
      Projections.over(new Materials(), new Stocks(), new Orders());

  @Test
  @DisplayName("花材ごとに、自分の在庫の合計から自分の出庫予定だけを引き、不足のある花材を先に並べる（BR14.4、BR16.1）")
  void calculatesEachMaterial() {
    addMaterial("m-rose", "バラ（赤）");
    addMaterial("m-gypsophila", "カスミソウ");
    enterStock("m-gypsophila", MORNING, 1, 3);
    enterStock("m-rose", MORNING, 10, 20);
    demand.add(new Demand("m-rose", day(21), 5));
    demand.add(new Demand("m-gypsophila", day(19), 2));
    demand.add(new Demand("m-gypsophila", day(20), 3));
    demand.add(new Demand("m-gypsophila", day(21), 3));

    List<MaterialProjection> result = project(NOW);

    assertThat(result).extracting(MaterialProjection::name).containsExactly("カスミソウ", "バラ（赤）");
    assertThat(result).allMatch(MaterialProjection::stockEntered);
    assertThat(result.get(1).countedAt()).contains(MORNING);
    assertThat(figures(result.get(1)))
        .containsExactly(
            "12-19 0 30/0",
            "12-20 0 30/0",
            "12-21 5 25/0",
            "12-22 0 25/0",
            "12-23 0 25/0",
            "12-24 0 25/0",
            "12-25 0 25/0");
    assertThat(figures(result.get(0)))
        .startsWith("12-19 2 2/0", "12-20 3 0/1", "12-21 3 0/4", "12-22 0 0/4");
  }

  @Test
  @DisplayName("在庫が未入力なら、出庫予定だけを返し、見込みと不足は空にする。0 本と入力した花材とは違う（BR7.2、AC4.4.4）")
  void leavesNotEnteredBlank() {
    addMaterial("m-gerbera", "ガーベラ");
    addMaterial("m-lily", "ユリ（白）");
    enterStock("m-lily", MORNING);
    demand.add(new Demand("m-gerbera", day(20), 5));

    List<MaterialProjection> result = project(NOW);

    MaterialProjection notEntered = result.get(0);
    assertThat(notEntered.stockEntered()).isFalse();
    assertThat(notEntered.countedAt()).isEmpty();
    assertThat(notEntered.days()).extracting(DayFigure::demand).startsWith(0L, 5L, 0L).hasSize(7);
    assertThat(notEntered.days())
        .allMatch(day -> day.available().isEmpty() && day.shortage().isEmpty());
    assertThat(result.get(1).stockEntered()).isTrue();
    assertThat(figures(result.get(1))).startsWith("12-19 0 0/0").hasSize(7);
  }

  @Test
  @DisplayName("今日と、在庫の入力日のうち一番早い日から、今日の 6 日後までの出庫予定を、1 回だけ尋ねる（W8、PD1）")
  void asksDemandOnce() {
    addMaterial("m-rose", "バラ（赤）");
    addMaterial("m-lily", "ユリ（白）");
    project(NOW);
    enterStock("m-rose", MORNING, 10);
    enterStock("m-lily", MORNING.minusDays(30), 10);
    project(NOW);

    assertThat(askedRanges).containsExactly("2026-12-19 2026-12-25", "2026-11-19 2026-12-25");
  }

  @Test
  @DisplayName("入力した日の前に出荷した受注は、ほかの花材のために読んでいても引かない。入力した日からは引く（BR7.1）")
  void ignoresDemandBeforeCounting() {
    addMaterial("m-rose", "バラ（赤）");
    addMaterial("m-lily", "ユリ（白）");
    enterStock("m-rose", MORNING.minusDays(1), 30);
    enterStock("m-lily", MORNING.minusDays(5), 10);
    demand.add(new Demand("m-rose", day(17), 7));
    demand.add(new Demand("m-rose", day(18), 4));

    assertThat(figures(project(NOW).getFirst())).startsWith("12-19 0 26/0");
  }

  @Test
  @DisplayName("開くたびに、そのときの内容で計算し直す。今日は日本時間の 0 時に変わる（BR7.3、BR9.3）")
  void calculatesEveryTime() {
    addMaterial("m-rose", "バラ（赤）");
    enterStock("m-rose", MORNING, 10);
    assertThat(figures(project(NOW).getFirst())).startsWith("12-19 0 10/0");

    demand.add(new Demand("m-rose", day(19), 4));

    assertThat(figures(project(NOW).getFirst())).startsWith("12-19 4 6/0");
    OffsetDateTime midnight = OffsetDateTime.parse("2026-12-20T00:00:00+09:00");
    assertThat(figures(project(midnight).getFirst()))
        .startsWith("12-20 0 6/0")
        .endsWith("12-26 0 6/0");
  }

  @Test
  @Tag("u6")
  @DisplayName("入荷予定、廃棄予定、期限切れ、確認待ち、入力が古い、内訳も返す（CT8）")
  void returnsEveryFigure() {
    addMaterial("m-rose", "バラ（赤）");
    enterStock("m-rose", MORNING.minusDays(1), 30);
    stocks.set(
        0,
        new StockView(
            "m-rose",
            List.of(new StockView.Lot(day(3), 8), new StockView.Lot(day(8), 30)),
            MORNING.minusDays(1),
            1));
    planArrivals("m-rose", new Arrival("a-1", day(18), 15), new Arrival("a-2", day(21), 20));
    demand.add(new Demand("m-rose", day(20), 5));

    MaterialProjection rose = project(NOW).getFirst();

    assertThat(rose.stale()).isTrue();
    assertThat(rose.expired()).hasValue(8);
    assertThat(rose.unconfirmedArrivals())
        .containsExactly(new MaterialProjection.UnconfirmedArrival(day(18), 15));
    assertThat(rose.days().stream().map(day -> day.arrival().orElseThrow()))
        .containsExactly(0L, 0L, 20L, 0L, 0L, 0L, 0L);
    assertThat(rose.days().stream().map(day -> day.discard().orElseThrow()))
        .containsExactly(0L, 0L, 0L, 0L, 25L, 0L, 0L);
    assertThat(rose.lots())
        .containsExactly(
            new LotFigure(LotFigure.Source.STOCK, day(8), 30, day(22)),
            new LotFigure(LotFigure.Source.PLANNED, day(21), 20, LocalDate.parse("2027-01-04")));
  }

  @Test
  @Tag("u6")
  @DisplayName("23:59:59 と 0:00:00 で、今日の列、期限切れ、確認待ち、入力が古いが、そろって 1 日進む（NFR14.6）")
  void movesAtMidnight() {
    addMaterial("m-rose", "バラ（赤）");
    stocks.add(new StockView("m-rose", List.of(new StockView.Lot(day(4), 8)), MORNING, 1));
    planArrivals("m-rose", new Arrival("a-1", day(19), 15));

    MaterialProjection before =
        project(OffsetDateTime.parse("2026-12-19T23:59:59+09:00")).getFirst();
    MaterialProjection after =
        project(OffsetDateTime.parse("2026-12-20T00:00:00+09:00")).getFirst();

    assertThat(before.days().getFirst().date()).isEqualTo(day(19));
    assertThat(before.days().getFirst().discard()).hasValue(8);
    assertThat(before.days().getFirst().arrival()).hasValue(15);
    assertThat(before.expired()).hasValue(0);
    assertThat(before.unconfirmedArrivals()).isEmpty();
    assertThat(before.stale()).isFalse();
    assertThat(after.days().getFirst().date()).isEqualTo(day(20));
    assertThat(after.days().getFirst().discard()).hasValue(0);
    assertThat(after.days().getFirst().arrival()).hasValue(0);
    assertThat(after.expired()).hasValue(8);
    assertThat(after.unconfirmedArrivals()).hasSize(1);
    assertThat(after.stale()).isTrue();
  }

  @Test
  @Tag("u6")
  @DisplayName("不足か廃棄のある花材だけに絞り込んでも、在庫が未入力で出庫予定のある花材の数は同じ（BR16.2、BR16.3）")
  void countsUnenteredRegardlessOfFilter() {
    addMaterial("m-rose", "バラ（赤）");
    addMaterial("m-gerbera", "ガーベラ");
    addMaterial("m-lily", "ユリ（白）");
    enterStock("m-rose", MORNING, 10);
    enterStock("m-lily", MORNING, 1);
    demand.add(new Demand("m-gerbera", day(20), 5));
    demand.add(new Demand("m-lily", day(20), 5));

    ProjectionResult all = projection.getProjection(7, false, NOW);
    ProjectionResult problems = projection.getProjection(7, true, NOW);

    assertThat(all.materials())
        .extracting(MaterialProjection::name)
        .containsExactly("ユリ（白）", "バラ（赤）", "ガーベラ");
    assertThat(problems.materials()).extracting(MaterialProjection::name).containsExactly("ユリ（白）");
    assertThat(all.unenteredWithDemand()).isEqualTo(1);
    assertThat(problems.unenteredWithDemand()).isEqualTo(1);
  }

  @Test
  @DisplayName("花材が 1 つもなければ、空の一覧を返す")
  void returnsNothingWithoutMaterials() {
    assertThat(project(NOW)).isEmpty();
  }

  @Test
  @Tag("u6")
  @DisplayName("花材が 1 つでもあるかは、絞り込みに関係なく返す。絞り込みで外れて一覧が空でも、花材はある（W16 の 6）")
  void tellsWhetherAnyMaterialRegardlessOfFilter() {
    assertThat(projection.getProjection(7, false, NOW).anyMaterial()).isFalse();
    assertThat(projection.getProjection(7, true, NOW).anyMaterial()).isFalse();

    addMaterial("m-rose", "バラ（赤）");
    enterStock("m-rose", MORNING, 10);
    ProjectionResult problems = projection.getProjection(7, true, NOW);

    assertThat(problems.materials()).isEmpty();
    assertThat(problems.anyMaterial()).isTrue();
    assertThat(projection.getProjection(7, false, NOW).anyMaterial()).isTrue();
  }

  private List<MaterialProjection> project(OffsetDateTime now) {
    return projection.getProjection(7, false, now).materials();
  }

  private void planArrivals(String materialId, Arrival... arrivals) {
    plans.add(new ArrivalPlanView(materialId, List.of(arrivals), Optional.of(MORNING), 1));
  }

  /** 「月日 出庫予定 見込み/不足」で並べる。 */
  private static List<String> figures(MaterialProjection material) {
    return material.days().stream()
        .map(day ->
            "%tm-%<td %d %d/%d"
                .formatted(
                    day.date(),
                    day.demand(),
                    day.available().orElseThrow(),
                    day.shortage().orElseThrow()))
        .toList();
  }

  /** 品質維持日数は 14 日。廃棄を見ない試験の 7 日間には、廃棄が入らない。 */
  private void addMaterial(String materialId, String name) {
    materials.add(new MaterialView(materialId, name, 14, 1));
  }

  private void enterStock(String materialId, OffsetDateTime countedAt, int... quantities) {
    List<StockView.Lot> lots = new ArrayList<>();
    for (int quantity : quantities) {
      lots.add(new StockView.Lot(countedAt.toLocalDate().minusDays(lots.size()), quantity));
    }
    stocks.add(new StockView(materialId, lots, countedAt, 1));
  }

  private static LocalDate day(int dayOfMonth) {
    return LocalDate.of(2026, 12, dayOfMonth);
  }

  private final class Materials extends ProductCatalog {

    private Materials() {
      super(null, null);
    }

    @Override
    public List<MaterialView> listMaterials() {
      return materials;
    }
  }

  private final class Stocks extends Inventory {

    private Stocks() {
      super(null, null, null);
    }

    @Override
    public List<StockView> listStocks() {
      return stocks;
    }

    @Override
    public List<ArrivalPlanView> listArrivalPlans() {
      return plans;
    }

    @Override
    public Optional<StockView> getStock(String materialId) {
      throw new AssertionError("花材ごとに読んではいけません（PD1）");
    }

    @Override
    public ArrivalPlanView getArrivalPlan(String materialId) {
      throw new AssertionError("花材ごとに読んではいけません（PD9）");
    }
  }

  private final class Orders extends Ordering {

    private Orders() {
      super(null, null);
    }

    @Override
    public List<Demand> getDemand(LocalDate from, LocalDate to) {
      askedRanges.add(from + " " + to);
      return demand.stream()
          .filter(
              found -> !found.shippingDate().isBefore(from) && !found.shippingDate().isAfter(to))
          .toList();
    }
  }
}
