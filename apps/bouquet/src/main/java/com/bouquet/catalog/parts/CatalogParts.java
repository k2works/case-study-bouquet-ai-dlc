package com.bouquet.catalog.parts;

import com.bouquet.shared.Result;
import java.time.LocalDate;
import java.util.List;

/** 商品の内容と、日数の計算です（契約 C3）。日数の足し算は、ここだけで行います（ADR-005）。 */
public interface CatalogParts {

  /**
   * 注文する花束の内容を読みます。販売停止の花束も返します。
   *
   * @param orderedOn 発注する日
   * @return 花束がなければ NOT_FOUND
   */
  Result<BouquetForOrder> bouquetForOrder(long bouquetId, LocalDate orderedOn);

  /**
   * 入荷した日ごとに、使える最後の日を求めます。
   *
   * @return 単品がなければ NOT_FOUND
   */
  Result<List<UsablePeriod>> usableUntil(long itemId, List<LocalDate> arrivedOn);

  /**
   * 発注の条件を読みます。
   *
   * @return 単品がなければ NOT_FOUND
   */
  Result<OrderingTerms> orderingTerms(long itemId, LocalDate orderedOn);
}
