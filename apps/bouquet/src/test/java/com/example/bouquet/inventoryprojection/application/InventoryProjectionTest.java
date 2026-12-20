package com.example.bouquet.inventoryprojection.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.inventory.application.Inventory;
import com.example.bouquet.inventory.application.StockView;
import com.example.bouquet.inventoryprojection.application.MaterialProjection.DayFigure;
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
  private final InventoryProjection projection =
      new InventoryProjection(new Materials(), new Stocks(), new Orders());

  @Test
  @DisplayName("花材ごとに、自分の在庫の合計から自分の出庫予定だけを引き、登録した順に並べる（BR7.1、BR1.3）")
  void calculatesEachMaterial() {
    addMaterial("m-rose", "バラ（赤）");
    addMaterial("m-gypsophila", "カスミソウ");
    enterStock("m-gypsophila", MORNING, 1, 3);
    enterStock("m-rose", MORNING, 10, 20);
    demand.add(new Demand("m-rose", day(21), 5));
    demand.add(new Demand("m-gypsophila", day(19), 2));
    demand.add(new Demand("m-gypsophila", day(20), 3));
    demand.add(new Demand("m-gypsophila", day(21), 3));

    List<MaterialProjection> result = projection.getProjection(7, NOW);

    assertThat(result).extracting(MaterialProjection::name).containsExactly("バラ（赤）", "カスミソウ");
    assertThat(result).allMatch(MaterialProjection::stockEntered);
    assertThat(result.get(0).countedAt()).contains(MORNING);
    assertThat(figures(result.get(0)))
        .containsExactly(
            "12-19 0 30/0",
            "12-20 0 30/0",
            "12-21 5 25/0",
            "12-22 0 25/0",
            "12-23 0 25/0",
            "12-24 0 25/0",
            "12-25 0 25/0");
    assertThat(figures(result.get(1)))
        .startsWith("12-19 2 2/0", "12-20 3 0/1", "12-21 3 0/4", "12-22 0 0/4");
  }

  @Test
  @DisplayName("在庫が未入力なら、出庫予定だけを返し、見込みと不足は空にする。0 本と入力した花材とは違う（BR7.2、AC4.4.4）")
  void leavesNotEnteredBlank() {
    addMaterial("m-gerbera", "ガーベラ");
    addMaterial("m-lily", "ユリ（白）");
    enterStock("m-lily", MORNING);
    demand.add(new Demand("m-gerbera", day(20), 5));

    List<MaterialProjection> result = projection.getProjection(7, NOW);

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
    projection.getProjection(7, NOW);
    enterStock("m-rose", MORNING, 10);
    enterStock("m-lily", MORNING.minusDays(30), 10);
    projection.getProjection(7, NOW);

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

    assertThat(figures(projection.getProjection(7, NOW).getFirst())).startsWith("12-19 0 26/0");
  }

  @Test
  @DisplayName("開くたびに、そのときの内容で計算し直す。今日は日本時間の 0 時に変わる（BR7.3、BR9.3）")
  void calculatesEveryTime() {
    addMaterial("m-rose", "バラ（赤）");
    enterStock("m-rose", MORNING, 10);
    assertThat(figures(projection.getProjection(7, NOW).getFirst())).startsWith("12-19 0 10/0");

    demand.add(new Demand("m-rose", day(19), 4));

    assertThat(figures(projection.getProjection(7, NOW).getFirst())).startsWith("12-19 4 6/0");
    OffsetDateTime midnight = OffsetDateTime.parse("2026-12-20T00:00:00+09:00");
    assertThat(figures(projection.getProjection(7, midnight).getFirst()))
        .startsWith("12-20 0 6/0")
        .endsWith("12-26 0 6/0");
  }

  @Test
  @DisplayName("花材が 1 つもなければ、空の一覧を返す")
  void returnsNothingWithoutMaterials() {
    assertThat(projection.getProjection(7, NOW)).isEmpty();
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

  private void addMaterial(String materialId, String name) {
    materials.add(new MaterialView(materialId, name, 5, 1));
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
    public Optional<StockView> getStock(String materialId) {
      throw new AssertionError("花材ごとに読んではいけません（PD1）");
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
