package com.bouquet.staffconsole;

import com.bouquet.shared.FieldError;
import com.bouquet.web.FieldTexts;
import java.util.List;

/** 受注一覧（S-03）の絞り込みの欄と、誤りの文章です（BR19.2）。 */
final class OrderFilterFields {

  /** 画面の上からの欄の並びと、文章です。 */
  static final FieldTexts TEXTS =
      new FieldTexts(List.of("deliveryDate", "shippingDate", "status"), OrderFilterFields::textOf);

  private OrderFilterFields() {}

  private static String textOf(FieldError error) {
    return switch (error.field()) {
      case "status" -> "状態を選び直してください。";
      case "deliveryDate" -> "届け日を日付で入力してください。例：2026-12-25";
      case "shippingDate" -> "出荷日を日付で入力してください。例：2026-12-25";
      default -> throw new IllegalArgumentException("知らない欄です：" + error.field());
    };
  }
}
