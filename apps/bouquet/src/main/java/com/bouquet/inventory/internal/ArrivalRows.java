package com.bouquet.inventory.internal;

import com.bouquet.inventory.screen.StockInput;
import com.bouquet.shared.FieldReason;
import com.bouquet.shared.InputCheck;
import com.bouquet.shared.Limits;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** 入荷予定の件の検査です（BR25.1、BR25.2）。 */
final class ArrivalRows {

  static final String ID = "arrivalId";
  static final String DATE = "arrivalDate";
  static final String QUANTITY = "arrivalQuantity";

  private final InputCheck check;
  private final LocalDate today;
  private final Map<Long, StoredArrival> existing;
  private final List<StockWrites.NewArrival> added = new ArrayList<>();
  private final Map<Long, CheckedStock.ArrivalChanges.Change> changed = new HashMap<>();
  private final Set<Long> deleted = new HashSet<>();
  private int counted;
  private int overRow = -1;

  /**
   * @param existing その単品のすべての入荷予定（数えた日より前の件も含む）。番号で引く
   */
  ArrivalRows(InputCheck check, LocalDate today, List<StoredArrival> existing) {
    this.check = check;
    this.today = today;
    this.existing = new HashMap<>();
    existing.forEach(arrival -> this.existing.put(arrival.arrivalId(), arrival));
  }

  /** 件を調べます。入力にない件は、そのまま残ります。 */
  CheckedStock.ArrivalChanges check(List<StockInput.Arrival> rows, LocalDate countedOn) {
    for (int i = 0; i < rows.size(); i++) {
      row(i, rows.get(i));
    }
    checkLimit(countedOn);
    return new CheckedStock.ArrivalChanges(
        added, List.copyOf(changed.values()), List.copyOf(deleted));
  }

  private void row(int index, StockInput.Arrival row) {
    InputCheck inRow = check.inRow(index);
    StoredArrival current = null;
    if (!InputCheck.strip(row.arrivalId()).isEmpty()) {
      current = known(inRow, row.arrivalId());
      if (current == null) {
        return;
      }
    }
    if (current != null && current.arrivesOn().isBefore(today)) {
      count(index);
    } else if (row.delete()) {
      deleteOrIgnore(current);
    } else {
      count(index);
      edit(inRow, row, current);
    }
  }

  /** この単品の件の番号なら、その件を返します。そうでなければ、その行に FORMAT を付けて null を返します（BR25.2）。 */
  private StoredArrival known(InputCheck inRow, String text) {
    int before = check.errorCount();
    long id = inRow.id(ID, text);
    if (check.errorCount() != before) {
      return null;
    }
    StoredArrival found = existing.get(id);
    if (found == null) {
      inRow.reject(ID, FieldReason.FORMAT);
    }
    return found;
  }

  private void deleteOrIgnore(StoredArrival current) {
    if (current != null) {
      deleted.add(current.arrivalId());
    }
  }

  private void count(int index) {
    counted++;
    if (counted == Limits.EXPECTED_ARRIVALS + 1) {
      overRow = index;
    }
  }

  /** 日付と数量を調べ、新しい件か、変える件に入れます。 */
  private void edit(InputCheck inRow, StockInput.Arrival row, StoredArrival current) {
    int before = check.errorCount();
    LocalDate date = Dates.valid(check, inRow, DATE, row.arrivesOn());
    if (date != null && date.isBefore(today)) {
      inRow.reject(DATE, FieldReason.TOO_EARLY, today.toString());
    }
    int quantity = inRow.integer(QUANTITY, row.quantity(), 1, Limits.QUANTITY);
    if (check.errorCount() != before) {
      return;
    }
    if (current == null) {
      added.add(new StockWrites.NewArrival(date, quantity));
    } else if (!date.equals(current.arrivesOn()) || quantity != current.quantity()) {
      changed.put(
          current.arrivalId(),
          new CheckedStock.ArrivalChanges.Change(current.arrivalId(), date, quantity));
    }
  }

  /**
   * 数えた日以降の件が 50 件を超えるときは、超えた件の行に、画面の件数が足りないなら数えた日に、断りを付けます（BR25.1、BR25.3）。
   *
   * <p>数えた日より前の件は、画面に出さず、数に入れません。
   */
  private void checkLimit(LocalDate countedOn) {
    if (countedOn == null || visibleAfter(countedOn) <= Limits.EXPECTED_ARRIVALS) {
      return;
    }
    String limit = String.valueOf(Limits.EXPECTED_ARRIVALS);
    if (overRow >= 0) {
      reject(check.inRow(overRow), DATE, overRow, limit);
    } else {
      reject(check, "countedOn", null, limit);
    }
  }

  private void reject(InputCheck target, String field, Integer row, String detail) {
    boolean already =
        check.errors().stream()
            .anyMatch(e -> e.field().equals(field) && Objects.equals(e.row(), row));
    if (!already) {
      target.reject(field, FieldReason.OUT_OF_RANGE, detail);
    }
  }

  /** 保存した後に、数えた日以降にある件の数です。 */
  private long visibleAfter(LocalDate countedOn) {
    long fromExisting =
        existing.values().stream()
            .filter(arrival -> !deleted.contains(arrival.arrivalId()))
            .map(arrival -> dateAfter(arrival))
            .filter(date -> !date.isBefore(countedOn))
            .count();
    long fromNew =
        added.stream().filter(arrival -> !arrival.arrivesOn().isBefore(countedOn)).count();
    return fromExisting + fromNew;
  }

  private LocalDate dateAfter(StoredArrival arrival) {
    CheckedStock.ArrivalChanges.Change change = changed.get(arrival.arrivalId());
    return change == null ? arrival.arrivesOn() : change.arrivesOn();
  }
}
