package com.example.bouquet.inventoryprojection.application;

import com.example.bouquet.inventory.application.Inventory;
import com.example.bouquet.inventory.application.StockView;
import com.example.bouquet.inventoryprojection.application.MaterialProjection.DayFigure;
import com.example.bouquet.inventoryprojection.domain.CountedStock;
import com.example.bouquet.inventoryprojection.domain.Forecast;
import com.example.bouquet.ordering.application.Demand;
import com.example.bouquet.ordering.application.Ordering;
import com.example.bouquet.productcatalog.application.MaterialView;
import com.example.bouquet.productcatalog.application.ProductCatalog;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.function.Function;
import java.util.function.ToLongFunction;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** 花材ごとの、これからの在庫の見込みを求める（CT8）。結果は保存せず、開くたびに計算する（BR7.3）。 */
@Service
public class InventoryProjection {

  private final ProductCatalog catalog;
  private final Inventory inventory;
  private final Ordering ordering;

  /** 花材、在庫、出庫予定を尋ねる相手を受け取る。 */
  public InventoryProjection(ProductCatalog catalog, Inventory inventory, Ordering ordering) {
    this.catalog = catalog;
    this.inventory = inventory;
    this.ordering = ordering;
  }

  /**
   * 今日から決めた日数の見込みを、花材を登録した順に返す。
   *
   * <p>花材、在庫、出庫予定は、同じ時点の内容を読む。途中でほかの人の保存が入っても、前と後の値を混ぜない（PD2）。
   */
  @Transactional(isolation = Isolation.SERIALIZABLE, readOnly = true)
  public List<MaterialProjection> getProjection(int days, OffsetDateTime now) {
    LocalDate today = now.toLocalDate();
    List<MaterialView> materials = catalog.listMaterials();
    Map<String, StockView> stocks =
        inventory.listStocks().stream()
            .collect(Collectors.toMap(StockView::materialId, Function.identity()));
    Map<String, Map<LocalDate, Long>> demand =
        ordering
            .getDemand(firstDateToRead(today, stocks.values()), today.plusDays(days - 1L))
            .stream()
            .collect(
                Collectors.groupingBy(
                    Demand::materialId, Collectors.toMap(Demand::shippingDate, Demand::quantity)));
    List<LocalDate> dates = today.datesUntil(today.plusDays(days)).toList();
    return materials.stream()
        .map(material -> {
          Map<LocalDate, Long> found = demand.getOrDefault(material.materialId(), Map.of());
          return project(
              material,
              Optional.ofNullable(stocks.get(material.materialId())),
              dates,
              date -> found.getOrDefault(date, 0L));
        })
        .toList();
  }

  /** 今日と、在庫の入力日のうち一番早い日（W8）。 */
  private static LocalDate firstDateToRead(LocalDate today, Collection<StockView> stocks) {
    return Stream.concat(
            Stream.of(today), stocks.stream().map(stock -> stock.countedAt().toLocalDate()))
        .min(LocalDate::compareTo)
        .orElseThrow();
  }

  private static MaterialProjection project(
      MaterialView material,
      Optional<StockView> stock,
      List<LocalDate> dates,
      ToLongFunction<LocalDate> demandOn) {
    Map<LocalDate, Forecast> forecasts =
        stock
            .<Map<LocalDate, Forecast>>map(
                entered -> counted(entered).forecast(dates.getFirst(), dates.size(), demandOn))
            .orElse(Map.of());
    return new MaterialProjection(
        material.materialId(),
        material.name(),
        stock.map(StockView::countedAt),
        dates.stream()
            .map(date -> figure(date, demandOn.applyAsLong(date), forecasts.get(date)))
            .toList());
  }

  private static CountedStock counted(StockView stock) {
    return new CountedStock(
        stock.lots().stream().mapToLong(StockView.Lot::quantity).sum(),
        stock.countedAt().toLocalDate());
  }

  /** 在庫が未入力なら、見込みがないので、本数を入れない（BR7.2）。 */
  private static DayFigure figure(LocalDate date, long demand, Forecast forecast) {
    return forecast == null
        ? new DayFigure(date, demand, OptionalLong.empty(), OptionalLong.empty())
        : new DayFigure(
            date,
            demand,
            OptionalLong.of(forecast.available()),
            OptionalLong.of(forecast.shortage()));
  }
}
