package com.bouquet.inventory.internal;

import com.bouquet.inventory.screen.StockInput;
import com.bouquet.shared.FieldReason;
import com.bouquet.shared.InputCheck;
import com.bouquet.shared.Result;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * 保存の入力を、最後まで調べます（BR24.1、BR24.2、BR25.1、BR25.2）。
 *
 * <p>欄ごとに、最初に当てはまった誤りを 1 つずつ、すべての欄の分を返します。数えた日が誤りのときは、数えた日に頼る検査（入荷日が数えた日より前か、使える最後の日）を行いません。
 */
final class StockInputCheck {

  static final String COUNTED_ON = "countedOn";

  private StockInputCheck() {}

  /**
   * @param existing その単品のすべての入荷予定。変える件と消す件が、この単品の件かを確かめるために使う
   * @param usableUntil 入荷日の一覧から、使える最後の日を求める（C3）
   */
  static Result<CheckedStock> check(
      StockInput input,
      LocalDate today,
      List<StoredArrival> existing,
      Function<List<LocalDate>, Map<LocalDate, LocalDate>> usableUntil) {
    InputCheck check = new InputCheck();
    LocalDate countedOn = countedOn(check, input.countedOn(), today);
    List<StoredLot> lots = new LotRows(check, countedOn).check(input.lots(), usableUntil);
    CheckedStock.ArrivalChanges arrivals =
        new ArrivalRows(check, today, existing).check(input.arrivals(), countedOn);
    return check.resultOf(() -> new CheckedStock(countedOn, lots, arrivals));
  }

  /** 数えた日を読みます。必須で、今日まで。誤りなら null を返します。 */
  private static LocalDate countedOn(InputCheck check, String text, LocalDate today) {
    LocalDate countedOn = Dates.valid(check, check, COUNTED_ON, text);
    if (countedOn != null && countedOn.isAfter(today)) {
      check.reject(COUNTED_ON, FieldReason.TOO_LATE, today.toString());
      return null;
    }
    return countedOn;
  }
}
