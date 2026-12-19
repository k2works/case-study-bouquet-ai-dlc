package com.example.bouquet.inventory.domain;

import com.example.bouquet.shared.FieldError;
import com.example.bouquet.shared.InputText;
import com.example.bouquet.shared.WholeNumber;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * 数えた在庫の入力。届いた文字のまま受け取る。
 *
 * @param rows 入荷日ごとの行
 * @param today 今日の日付。日本時間
 */
public record StockCount(List<Row> rows, LocalDate today) {

  /**
   * 入荷分の行の入力。
   *
   * @param arrivedOn 入荷日
   * @param quantity 残りの本数
   */
  public record Row(String arrivedOn, String quantity) {

    /** 前後の空白を除く。 */
    public Row {
      arrivedOn = InputText.strip(arrivedOn);
      quantity = InputText.strip(quantity);
    }

    /** 入荷日。日付として読めなければ空。 */
    private Optional<LocalDate> date() {
      try {
        return Optional.of(LocalDate.parse(arrivedOn));
      } catch (DateTimeParseException notDate) {
        return Optional.empty();
      }
    }
  }

  /** 行を、あとから変えられない並びにする。 */
  public StockCount {
    rows = List.copyOf(rows);
  }

  /** 見つかった誤りを、行の番号を付けてすべて返す（BR6.2）。 */
  public List<FieldError> errors() {
    List<FieldError> errors = new ArrayList<>();
    Set<LocalDate> earlierDates = new HashSet<>();
    for (int row = 0; row < rows.size(); row++) {
      addError(errors, row, "arrivedOn", dateError(rows.get(row), earlierDates));
      addError(errors, row, "quantity", quantityError(rows.get(row).quantity()));
    }
    return List.copyOf(errors);
  }

  /** 誤りがないときの入荷分。 */
  public List<Lot> lots() {
    return rows.stream()
        .map(row ->
            new Lot(row.date().orElseThrow(), WholeNumber.parse(row.quantity()).orElseThrow()))
        .toList();
  }

  /** 日付として読めない文字は、選んでいないのと同じに扱う。 */
  private Optional<FieldError.Kind> dateError(Row row, Set<LocalDate> earlierDates) {
    Optional<LocalDate> date = row.date();
    if (date.isEmpty()) {
      return Optional.of(FieldError.Kind.REQUIRED);
    }
    if (date.get().isAfter(today)) {
      return Optional.of(FieldError.Kind.FUTURE_DATE);
    }
    return earlierDates.add(date.get())
        ? Optional.empty()
        : Optional.of(FieldError.Kind.DUPLICATE_DATE);
  }

  private static Optional<FieldError.Kind> quantityError(String quantity) {
    if (quantity.isEmpty()) {
      return Optional.of(FieldError.Kind.REQUIRED);
    }
    return WholeNumber.parse(quantity).isPresent()
        ? Optional.empty()
        : Optional.of(FieldError.Kind.NOT_NON_NEGATIVE_INTEGER);
  }

  private static void addError(
      List<FieldError> errors, int row, String field, Optional<FieldError.Kind> kind) {
    kind.ifPresent(found -> errors.add(FieldError.inRow(row, field, found)));
  }
}
