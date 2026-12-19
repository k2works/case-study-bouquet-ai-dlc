package com.bouquet.catalog.internal;

import com.bouquet.catalog.parts.BouquetForOrder;
import com.bouquet.catalog.parts.CatalogParts;
import com.bouquet.catalog.parts.OrderingTerms;
import com.bouquet.catalog.parts.UsablePeriod;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;

/** ほかの業務の部品に、商品の内容と日数を渡します（契約 C3）。 */
@Service
class CatalogPartsService implements CatalogParts {

  private final ItemRepository items;
  private final CatalogReader reader;

  CatalogPartsService(ItemRepository items, CatalogReader reader) {
    this.items = items;
    this.reader = reader;
  }

  @Override
  public Result<BouquetForOrder> bouquetForOrder(long bouquetId, LocalDate orderedOn) {
    return found(reader.findBouquet(bouquetId))
        .map(bouquet ->
            new BouquetForOrder(
                bouquet, orderedOn.plusDays(reader.longestLeadTimeDays(bouquetId))));
  }

  @Override
  public Result<List<UsablePeriod>> usableUntil(long itemId, List<LocalDate> arrivedOn) {
    return found(items.findById(itemId))
        .map(item ->
            arrivedOn.stream()
                .map(date -> new UsablePeriod(date, item.usableUntil(date)))
                .toList());
  }

  @Override
  public Result<OrderingTerms> orderingTerms(long itemId, LocalDate orderedOn) {
    return found(items.findById(itemId))
        .map(item ->
            new OrderingTerms(
                item.name(), item.purchaseUnit(), item.leadTimeDays(), item.arrivesOn(orderedOn)));
  }

  private static <T> Result<T> found(Optional<T> value) {
    return value.map(Result::ok).orElseGet(() -> Result.refused(RefusalReason.NOT_FOUND));
  }
}
