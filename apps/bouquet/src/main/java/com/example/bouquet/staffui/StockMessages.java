package com.example.bouquet.staffui;

import com.example.bouquet.inventory.application.LotInput;
import com.example.bouquet.shared.FieldError;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** S4 の入力の誤りを、欄の id と直し方の文の組にする（BR13.1）。 */
final class StockMessages {

  private static final String QUANTITY = "本数は 0 以上の整数で入力してください";
  private static final String NO_ARRIVED_ON = "入荷日を選んでください";
  private static final String FUTURE_ARRIVED_ON = "在庫の入荷日は、今日までの日を選んでください";

  private StockMessages() {}

  /** 現在の在庫の誤り。 */
  static Map<String, String> ofStock(List<FieldError> errors, List<LotInput> lots) {
    Map<String, String> messages = new LinkedHashMap<>();
    for (FieldError error : errors) {
      int row = error.row().orElseThrow();
      messages.put(error.field() + "-" + row, inRow(row, stockMessage(error, lots)));
    }
    return messages;
  }

  /**
   * 入荷予定の誤り。
   *
   * @param positions 保存に渡した行の、画面での位置。印の付いた行を除いて渡すので、番号がずれる
   */
  static Map<String, String> ofArrivals(List<FieldError> errors, List<Integer> positions) {
    Map<String, String> messages = new LinkedHashMap<>();
    for (FieldError error : errors) {
      int row = positions.get(error.row().orElseThrow());
      switch (error.kind()) {
        case ARRIVAL_GONE ->
            messages.put("arrival-" + row, inRow(row, "この予定は、もう在庫に移されたか、消されています。行を除いてください"));
        case PAST_DATE -> messages.put("expectedOn-" + row, inRow(row, "入荷する日は、今日からの日を選んでください"));
        default -> {
          boolean date = error.field().equals("expectedOn");
          messages.put(
              (date ? "expectedOn-" : "arrivalQuantity-") + row,
              inRow(row, date ? "入荷する日を選んでください" : QUANTITY));
        }
      }
    }
    return messages;
  }

  /** 入荷の窓の誤り。 */
  static Map<String, String> ofReceipt(List<FieldError> errors) {
    Map<String, String> messages = new LinkedHashMap<>();
    for (FieldError error : errors) {
      if (error.field().equals("quantity")) {
        messages.put("receivedQuantity", QUANTITY);
      } else {
        messages.put(
            "receivedOn",
            error.kind() == FieldError.Kind.FUTURE_DATE ? FUTURE_ARRIVED_ON : NO_ARRIVED_ON);
      }
    }
    return messages;
  }

  private static String stockMessage(FieldError error, List<LotInput> lots) {
    if (error.field().equals("quantity")) {
      return QUANTITY;
    }
    return switch (error.kind()) {
      case FUTURE_DATE -> FUTURE_ARRIVED_ON;
      case DUPLICATE_DATE -> {
        String date = lots.get(error.row().orElseThrow()).arrivedOn();
        long rows = lots.stream().filter(lot -> lot.arrivedOn().equals(date)).count();
        yield DateTexts.date(LocalDate.parse(date.strip()))
            + " の行が "
            + rows
            + " つあります。1 つにまとめてください";
      }
      default -> NO_ARRIVED_ON;
    };
  }

  private static String inRow(int row, String message) {
    return (row + 1) + " 行目：" + message;
  }
}
