package com.example.bouquet.inventoryprojection.application;

import com.example.bouquet.inventory.application.ArrivalPlanView;
import com.example.bouquet.inventory.application.StockView;
import com.example.bouquet.inventoryprojection.application.MaterialProjection.DayFigure;
import com.example.bouquet.inventoryprojection.application.MaterialProjection.LotFigure;
import com.example.bouquet.inventoryprojection.application.MaterialProjection.UnconfirmedArrival;
import com.example.bouquet.inventoryprojection.domain.EnteredStock;
import com.example.bouquet.inventoryprojection.domain.ForecastList;
import com.example.bouquet.inventoryprojection.domain.Lot;
import com.example.bouquet.inventoryprojection.domain.MaterialFacts;
import com.example.bouquet.inventoryprojection.domain.MaterialForecast;
import com.example.bouquet.inventoryprojection.domain.Period;
import com.example.bouquet.ordering.application.Demand;
import com.example.bouquet.productcatalog.application.MaterialView;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/** 花材ごとの、これからの在庫の見込みを求める（CT8）。結果は保存せず、開くたびに計算する（BR7.3）。 */
@Service
public class InventoryProjection {

  private final ProjectionReader reader;

  InventoryProjection(ProjectionReader reader) {
    this.reader = reader;
  }

  /**
   * 今日から決めた日数の見込みを、不足、廃棄、そのほかの順に返す。
   *
   * @param days 今日からの日数
   * @param onlyProblems 不足か廃棄のある花材だけにするか
   * @param now 今の日時。日本時間
   */
  public ProjectionResult getProjection(int days, boolean onlyProblems, OffsetDateTime now) {
    Period period = new Period(now.toLocalDate(), days);
    ProjectionReader.Sources sources = reader.read(period);
    ForecastList<Material> forecasts = forecast(sources, period);
    return new ProjectionResult(
        forecasts.arranged(onlyProblems).stream().map(InventoryProjection::project).toList(),
        forecasts.unenteredWithDemand(),
        !sources.materials().isEmpty());
  }

  /** 花材と、入力してあればその在庫。 */
  private record Material(MaterialView view, Optional<StockView> stock) {}

  private static ForecastList<Material> forecast(ProjectionReader.Sources sources, Period period) {
    Map<String, StockView> stocks =
        sources.stocks().stream()
            .collect(Collectors.toMap(StockView::materialId, Function.identity()));
    Map<String, List<Lot>> arrivals =
        sources.arrivalPlans().stream()
            .collect(Collectors.toMap(ArrivalPlanView::materialId, InventoryProjection::arrivals));
    Map<String, Map<LocalDate, Long>> demand =
        sources.demand().stream()
            .collect(
                Collectors.groupingBy(
                    Demand::materialId, Collectors.toMap(Demand::shippingDate, Demand::quantity)));
    return new ForecastList<>(
        sources.materials().stream()
            .map(view -> {
              Material material =
                  new Material(view, Optional.ofNullable(stocks.get(view.materialId())));
              MaterialFacts facts =
                  new MaterialFacts(
                      view.shelfLifeDays(),
                      material.stock().map(InventoryProjection::entered),
                      arrivals.getOrDefault(view.materialId(), List.of()),
                      demand.getOrDefault(view.materialId(), Map.of()));
              return new ForecastList.Line<>(material, facts.forecast(period));
            })
            .toList());
  }

  private static EnteredStock entered(StockView stock) {
    return new EnteredStock(
        stock.countedAt(),
        stock.lots().stream().map(lot -> new Lot(lot.arrivedOn(), lot.quantity())).toList());
  }

  private static List<Lot> arrivals(ArrivalPlanView plan) {
    return plan.arrivals().stream()
        .map(arrival -> new Lot(arrival.expectedOn(), arrival.quantity()))
        .toList();
  }

  private static MaterialProjection project(ForecastList.Line<Material> line) {
    MaterialView view = line.material().view();
    MaterialForecast forecast = line.forecast();
    return new MaterialProjection(
        view.materialId(),
        view.name(),
        line.material().stock().map(StockView::countedAt),
        forecast.stale(),
        forecast.days().stream().map(DayFigure::of).toList(),
        forecast.expired(),
        forecast.unconfirmed().stream().map(UnconfirmedArrival::of).toList(),
        forecast.lots().stream().map(LotFigure::of).toList());
  }
}
