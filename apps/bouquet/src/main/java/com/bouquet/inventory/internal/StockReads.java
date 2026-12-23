package com.bouquet.inventory.internal;

import com.bouquet.catalog.parts.CatalogParts;
import com.bouquet.catalog.parts.UsablePeriod;
import com.bouquet.inventory.screen.StockForm;
import com.bouquet.shared.Result;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** 選んだ単品の在庫と入荷予定を、画面の形に読みます（BR24.5、BR24.6、BR25.2、BR25.3）。 */
@Component
class StockReads {

  private final StockQueries queries;
  private final CatalogParts catalog;

  StockReads(StockQueries queries, CatalogParts catalog) {
    this.queries = queries;
    this.catalog = catalog;
  }

  /**
   * 選んだ単品の内容を読みます。使える最後の日は、単品の今の品質維持日数で求め直します。
   *
   * @return 単品がなければ NOT_FOUND
   */
  Result<StockForm> form(long itemId, LocalDate today) {
    Optional<StoredStock> stock = queries.stock(itemId);
    List<StoredLot> lots = queries.lots(itemId);
    List<StoredArrival> arrivals =
        stock.map(s -> queries.arrivalsFrom(itemId, s.countedOn())).orElse(List.of());
    return catalog
        .usableUntil(itemId, lots.stream().map(StoredLot::arrivedOn).toList())
        .map(periods -> formOf(itemId, today, stock, lots, periods, arrivals));
  }

  private static StockForm formOf(
      long itemId,
      LocalDate today,
      Optional<StoredStock> stock,
      List<StoredLot> lots,
      List<UsablePeriod> periods,
      List<StoredArrival> arrivals) {
    return new StockForm(
        itemId,
        today,
        stock.map(StoredStock::countedOn).orElse(null),
        stock.map(StoredStock::version).orElse(0),
        stock.map(s -> !s.countedOn().equals(today)).orElse(true),
        lotRows(lots, periods),
        arrivals.stream()
            .map(a ->
                new StockForm.Arrival(
                    a.arrivalId(), a.arrivesOn(), a.quantity(), !a.arrivesOn().isBefore(today)))
            .toList(),
        stock.map(StoredStock::updatedAt).orElse(null),
        stock.map(StoredStock::updatedByName).orElse(null));
  }

  private static List<StockForm.Lot> lotRows(List<StoredLot> lots, List<UsablePeriod> periods) {
    return java.util.stream.IntStream.range(0, lots.size())
        .mapToObj(i ->
            new StockForm.Lot(
                lots.get(i).arrivedOn(), lots.get(i).quantity(), periods.get(i).usableUntil()))
        .toList();
  }
}
