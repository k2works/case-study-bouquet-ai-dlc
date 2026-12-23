package com.bouquet.staffconsole;

import com.bouquet.shared.FieldError;
import com.bouquet.shared.Limits;
import com.bouquet.web.DisplayText;
import com.bouquet.web.FieldTexts;
import java.time.LocalDate;
import java.util.Arrays;

/** 在庫と入荷予定の画面（S-06）の欄です。名前と理由から、誤りの文章を作ります（interaction-spec.md の「入力の誤りの文章」）。 */
enum StockField {
  COUNTED_ON("countedOn", "数えた日"),
  LOT_ARRIVED_ON("lotArrivedOn", "入荷した日"),
  LOT_QUANTITY("lotQuantity", "残りの数量"),
  ARRIVAL_DATE("arrivalDate", "入荷する日"),
  ARRIVAL_QUANTITY("arrivalQuantity", "入荷予定の数量"),
  ARRIVAL_ID("arrivalId", "入荷予定");

  /** S-06 の、欄の並びと文章です。 */
  static final FieldTexts TEXTS =
      new FieldTexts(
          Arrays.stream(values()).map(one -> one.field).toList(),
          error ->
              Arrays.stream(values())
                  .filter(one -> one.field.equals(error.field()))
                  .findFirst()
                  .orElseThrow(() -> new IllegalArgumentException("知らない欄です：" + error.field()))
                  .messageOf(error));

  private static final DisplayText DATES = new DisplayText();

  private final String field;
  private final String label;

  StockField(String field, String label) {
    this.field = field;
    this.label = label;
  }

  private String messageOf(FieldError error) {
    return switch (error.reason()) {
      case EMPTY -> label + "を入力してください。";
      case FORMAT -> formatMessage();
      case DUPLICATE -> "同じ入荷した日の行があります。1 行にまとめてください。";
      case TOO_EARLY -> "今日以降の日付を入力してください。";
      case TOO_LATE -> tooLate();
      case OUT_OF_RANGE -> outOfRange(error.detail());
      default -> label + "を入力し直してください。";
    };
  }

  private String formatMessage() {
    return switch (this) {
      case ARRIVAL_ID -> "直せない入荷予定が含まれています。画面を開き直してください。";
      case LOT_QUANTITY -> "0 以上の整数を入力してください。";
      case ARRIVAL_QUANTITY -> "1 以上の整数を入力してください。";
      default -> "日付の形で入力してください。例：2026-12-21";
    };
  }

  private String tooLate() {
    return this == COUNTED_ON ? "今日までの日付を入力してください。" : "数えた日より前の日付を入力してください。今日届く分は、入荷予定に入れてください。";
  }

  /** 数量は範囲の外（下限は詳細がなく、上限は詳細が上限）、日付は件数の上限か使える最後の日です。 */
  private String outOfRange(String detail) {
    return switch (this) {
      case LOT_ARRIVED_ON ->
          isLimit(detail)
              ? "在庫の行は " + Limits.STOCK_LOT_ROWS + " 行までにしてください。"
              : "使える最後の日（" + DATES.staffDate(LocalDate.parse(detail)) + "）を過ぎています。";
      case ARRIVAL_DATE -> "入荷予定は " + Limits.EXPECTED_ARRIVALS + " 件までにしてください。";
      case COUNTED_ON ->
          "この数えた日だと、入荷予定が " + Limits.EXPECTED_ARRIVALS + " 件を超えます。数えた日を後にするか、入荷予定を削除してください。";
      default -> quantityMessage(detail);
    };
  }

  private String quantityMessage(String detail) {
    int min = this == LOT_QUANTITY ? 0 : 1;
    return detail == null
        ? min + " 以上の整数を入力してください。"
        : "%,d 以下の整数を入力してください。".formatted(Integer.parseInt(detail));
  }

  private static boolean isLimit(String detail) {
    return detail != null && !detail.contains("-");
  }
}
