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
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.Supplier;

/**
 * 入荷予定の入力。届いた文字のまま受け取る。
 *
 * @param rows 予定ごとの行
 * @param today 今日の日付。日本時間
 */
public record ArrivalPlanEntry(List<Row> rows, LocalDate today) {

  /**
   * 予定の行の入力。
   *
   * @param arrivalId 予定の番号。新しい行では空
   * @param expectedOn 入荷する日
   * @param quantity 本数
   */
  public record Row(String arrivalId, String expectedOn, String quantity) {

    /** 前後の空白を除く。 */
    public Row {
      arrivalId = InputText.strip(arrivalId);
      expectedOn = InputText.strip(expectedOn);
      quantity = InputText.strip(quantity);
    }

    private boolean isNew() {
      return arrivalId.isEmpty();
    }

    /** 入荷する日。日付として読めなければ空。 */
    private Optional<LocalDate> date() {
      try {
        return Optional.of(LocalDate.parse(expectedOn));
      } catch (DateTimeParseException notDate) {
        return Optional.empty();
      }
    }

    /** 保存済みの行と、日も本数も同じか。 */
    private boolean isSameAs(PlannedArrival saved) {
      return date().equals(Optional.of(saved.expectedOn()))
          && WholeNumber.parse(quantity).equals(OptionalInt.of(saved.quantity()));
    }
  }

  /** 行を、あとから変えられない並びにする。 */
  public ArrivalPlanEntry {
    rows = List.copyOf(rows);
  }

  /**
   * 見つかった誤りを、行の番号を付けてすべて返す（BR10.1）。
   *
   * @param opened 画面を開いたときの版の、保存済みの入荷予定。ほかの人が先に変えていれば空にする。
   *     空のときは、ほかの人が直したための違いを、この人の誤りにしない（BR10.4、BR10.6）
   */
  public List<FieldError> errors(Optional<ArrivalPlan> opened) {
    List<FieldError> errors = new ArrayList<>();
    Set<String> earlierIds = new HashSet<>();
    for (int index = 0; index < rows.size(); index++) {
      Row row = rows.get(index);
      Optional<PlannedArrival> saved = opened.flatMap(plan -> plan.find(row.arrivalId()));
      boolean gone =
          !row.isNew()
              && opened.isPresent()
              && (saved.isEmpty() || !earlierIds.add(row.arrivalId()));
      if (gone) {
        errors.add(FieldError.inRow(index, "arrivalId", FieldError.Kind.ARRIVAL_GONE));
      }
      boolean checksPast = row.isNew() || (opened.isPresent() && !gone);
      addError(errors, index, "expectedOn", dateError(row, saved, checksPast));
      addError(errors, index, "quantity", quantityError(row.quantity()));
    }
    return List.copyOf(errors);
  }

  /** 誤りがないときの、予定の行。新しい行には、番号を付ける。 */
  public List<PlannedArrival> arrivals(Supplier<String> newId) {
    return rows.stream()
        .map(row ->
            new PlannedArrival(
                row.isNew() ? newId.get() : row.arrivalId(),
                row.date().orElseThrow(),
                WholeNumber.parse(row.quantity()).orElseThrow()))
        .toList();
  }

  /** 日付として読めない文字は、選んでいないのと同じに扱う。 */
  private Optional<FieldError.Kind> dateError(
      Row row, Optional<PlannedArrival> saved, boolean checksPast) {
    Optional<LocalDate> date = row.date();
    if (date.isEmpty()) {
      return Optional.of(FieldError.Kind.REQUIRED);
    }
    return checksPast && isRefusedAsPast(row, date.get(), saved)
        ? Optional.of(FieldError.Kind.PAST_DATE)
        : Optional.empty();
  }

  /** 日を過ぎた行は、前と同じときだけ受け付ける。ほかの行は、今日からの日だけ（BR10.4）。 */
  private boolean isRefusedAsPast(Row row, LocalDate date, Optional<PlannedArrival> saved) {
    return saved
        .filter(arrival -> arrival.expectedOn().isBefore(today))
        .map(arrival -> !row.isSameAs(arrival))
        .orElse(date.isBefore(today));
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
