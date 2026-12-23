package bouquet.staffweb;

import bouquet.catalog.Catalog;
import bouquet.catalog.Item;
import bouquet.purchasing.PurchaseOrder;
import bouquet.purchasing.Purchasing;
import bouquet.purchasing.calculation.ArrivalDates;
import bouquet.purchasing.calculation.Problem;
import bouquet.purchasing.calculation.PurchaseState;
import bouquet.shared.BusinessCalendar;
import bouquet.shared.FieldError;
import bouquet.shared.InputNormalizer;
import bouquet.shared.JapaneseText;
import bouquet.shared.Refusal;
import bouquet.shared.Result;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/** 発注の画面（S4、S5）が共通で使う、見せ方と、入力の読み方。 */
@Component
class PurchaseViews {
  /** 待ちきれなかったときの文（NFR7.12）。入力は残す。 */
  static final String BUSY = "ほかの操作が続いています。もう一度試してください。";

  /** 一覧の 1 行。状態は、文字と記号で示す。 */
  record Row(
      String number,
      String itemCode,
      String itemName,
      String supplier,
      int ordered,
      String expected,
      String state,
      String mark,
      boolean isOverdue,
      boolean isOpen,
      @Nullable String received,
      int version,
      String detailNote) {}

  private final Catalog catalog;
  private final BusinessCalendar calendar;
  private final Purchasing purchasing;

  PurchaseViews(Catalog catalog, BusinessCalendar calendar, Purchasing purchasing) {
    this.catalog = catalog;
    this.calendar = calendar;
    this.purchasing = purchasing;
  }

  List<Row> rowsOf(List<PurchaseOrder> orders) {
    var today = calendar.today();
    var names = namesOf(orders.stream().map(PurchaseOrder::itemCode).distinct().toList());
    return orders.stream().map(order -> rowOf(order, today, names)).toList();
  }

  private static Row rowOf(PurchaseOrder order, LocalDate today, Map<String, String> names) {
    var state = order.stateOn(today);
    var received =
        order.receivedDate() == null || order.receivedQuantity() == null
            ? null
            : "%s に %d 本"
                .formatted(JapaneseText.shortDate(order.receivedDate()), order.receivedQuantity());
    var difference =
        order.receivedQuantity() == null
            ? ""
            : bouquet.purchasing.calculation.Differences.receiptText(
                order.receivedQuantity(), order.orderedQuantity());
    return new Row(
        order.purchaseNumber(),
        order.itemCode(),
        names.getOrDefault(order.itemCode(), ""),
        order.supplierName(),
        order.orderedQuantity(),
        JapaneseText.date(order.expectedArrivalDate()),
        state.label(),
        state.mark(),
        state == PurchaseState.OVERDUE,
        state.isOpen(),
        received,
        order.version(),
        order.receivedQuantity() != null && order.receivedQuantity() != order.orderedQuantity()
            ? difference
            : "");
  }

  Map<String, String> namesOf(List<String> codes) {
    if (codes.isEmpty()) {
      return Map.of();
    }
    return catalog.getItems(codes).stream().collect(Collectors.toMap(Item::itemCode, Item::name));
  }

  /** 日付の文字。読めなければ null。 */
  static @Nullable LocalDate dateOf(@Nullable String text) {
    try {
      return LocalDate.parse(InputNormalizer.text(text));
    } catch (DateTimeParseException e) {
      return null;
    }
  }

  /** 項目の名前を、画面の欄の名前に直す。 */
  static List<FieldError> toFormFields(List<FieldError> errors, Map<String, String> names) {
    return errors.stream()
        .map(error ->
            new FieldError(names.getOrDefault(error.field(), error.field()), error.message()))
        .toList();
  }

  /** 断りの最初の文。 */
  static String firstMessage(Refusal refusal, String fallback) {
    return refusal.fieldErrors().stream().map(FieldError::message).findFirst().orElse(fallback);
  }

  /** 結果が待ちきれなかった断りか。 */
  static boolean isBusy(Result<?> result) {
    return !result.isDone() && result.refusal().reason().equals("lock-timeout");
  }

  /** 入荷予定日の入力の確かめ（BR25.1）。範囲外なら、断りの文を返す。 */
  @Nullable String arrivalProblem(PurchaseOrder order, @Nullable LocalDate date) {
    if (date == null) {
      return "入荷予定日は 2026-04-10 のような形で入れてください。";
    }
    var item = purchasing.findItem(order.itemCode()).orElseThrow();
    var today = calendar.today();
    return ArrivalDates.checkChange(
            date, today, item.leadTimeDays(), order.expectedArrivalDate().isBefore(today))
        .stream()
        .map(Problem::message)
        .findFirst()
        .orElse(null);
  }
}
