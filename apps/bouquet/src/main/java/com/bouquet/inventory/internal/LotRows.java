package com.bouquet.inventory.internal;

import com.bouquet.inventory.screen.StockInput;
import com.bouquet.shared.FieldReason;
import com.bouquet.shared.InputCheck;
import com.bouquet.shared.Limits;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/** 入荷日ごとの在庫の行の検査です（BR24.1、BR24.2）。 */
final class LotRows {

  static final String ARRIVED_ON = "lotArrivedOn";
  static final String QUANTITY = "lotQuantity";

  private final InputCheck check;
  private final LocalDate countedOn;
  private final Set<LocalDate> seen = new HashSet<>();
  private final List<Pending> pending = new ArrayList<>();
  private final List<StoredLot> lots = new ArrayList<>();

  /**
   * @param countedOn 数えた日。誤りのときは null で、数えた日に頼る検査をしない
   */
  LotRows(InputCheck check, LocalDate countedOn) {
    this.check = check;
    this.countedOn = countedOn;
  }

  /**
   * 行を調べ、残す行を返します。
   *
   * @param usableUntil 入荷日の一覧から、入荷日ごとの使える最後の日を求める（C3）
   */
  List<StoredLot> check(
      List<StockInput.Lot> rows, Function<List<LocalDate>, Map<LocalDate, LocalDate>> usableUntil) {
    for (int i = 0; i < rows.size(); i++) {
      row(i, rows.get(i));
    }
    checkUsable(usableUntil);
    return lots;
  }

  private void row(int index, StockInput.Lot row) {
    InputCheck inRow = check.inRow(index);
    LocalDate arrivedOn =
        index == Limits.STOCK_LOT_ROWS ? rejectOver(inRow) : arrivedOn(inRow, row.arrivedOn());
    int before = check.errorCount();
    int quantity = inRow.integer(QUANTITY, row.quantity(), 0, Limits.QUANTITY);
    boolean quantityOk = check.errorCount() == before;
    if (arrivedOn != null && quantityOk) {
      lots.add(new StoredLot(arrivedOn, quantity));
      if (quantity > 0 && countedOn != null) {
        pending.add(new Pending(index, arrivedOn));
      }
    }
  }

  /** 行が 50 行を超えたとき、51 行目に断りを付けます。 */
  private LocalDate rejectOver(InputCheck inRow) {
    inRow.reject(ARRIVED_ON, FieldReason.OUT_OF_RANGE, String.valueOf(Limits.STOCK_LOT_ROWS));
    return null;
  }

  /** 空、形、範囲、重なりの順に調べ、最初の誤りで止めます。誤りなら null を返します。 */
  private LocalDate arrivedOn(InputCheck inRow, String text) {
    LocalDate arrivedOn = Dates.valid(check, inRow, ARRIVED_ON, text);
    if (arrivedOn == null) {
      return null;
    }
    if (countedOn != null && !arrivedOn.isBefore(countedOn)) {
      inRow.reject(ARRIVED_ON, FieldReason.TOO_LATE, countedOn.minusDays(1).toString());
      return null;
    }
    if (!seen.add(arrivedOn)) {
      inRow.reject(ARRIVED_ON, FieldReason.DUPLICATE);
      return null;
    }
    return arrivedOn;
  }

  /** 使える最後の日が数えた日より前の行を断ります。数量が 0 の行は調べません（BR24.2）。 */
  private void checkUsable(Function<List<LocalDate>, Map<LocalDate, LocalDate>> usableUntil) {
    if (pending.isEmpty()) {
      return;
    }
    Map<LocalDate, LocalDate> days =
        usableUntil.apply(pending.stream().map(Pending::arrivedOn).distinct().toList());
    for (Pending row : pending) {
      LocalDate last = days.get(row.arrivedOn());
      if (last.isBefore(countedOn)) {
        check.inRow(row.index()).reject(ARRIVED_ON, FieldReason.OUT_OF_RANGE, last.toString());
      }
    }
  }

  /** 使える最後の日を調べる行です。 */
  private record Pending(int index, LocalDate arrivedOn) {}
}
