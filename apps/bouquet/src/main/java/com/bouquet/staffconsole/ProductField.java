package com.bouquet.staffconsole;

import com.bouquet.shared.FieldError;
import com.bouquet.shared.FieldReason;
import com.bouquet.shared.Limits;
import com.bouquet.web.FieldTexts;
import java.util.List;
import java.util.stream.Stream;

/** 単品と花束の画面の欄です。名前と理由から、誤りの文章を作ります（rules.md の「入力の誤りの文章」）。 */
enum ProductField {
  ITEM_NAME("name", "単品名"),
  SHELF_LIFE_DAYS("shelfLifeDays", "品質維持日数"),
  PURCHASE_UNIT("purchaseUnit", "購入単位"),
  LEAD_TIME_DAYS("leadTimeDays", "リードタイム"),
  SUPPLIER_NAME("supplierName", "仕入先"),
  BOUQUET_NAME("name", "花束の名前"),
  PRICE("price", "価格"),
  COMPOSITION("composition", "使う単品"),
  ITEM("itemId", "単品"),
  QUANTITY("quantity", "数量"),
  SALE_STATUS("saleStatus", "状態");

  /** 単品の画面（S-04b）の、欄の並びと文章です。 */
  static final FieldTexts ITEM_TEXTS =
      textsOf(ITEM_NAME, SHELF_LIFE_DAYS, PURCHASE_UNIT, LEAD_TIME_DAYS, SUPPLIER_NAME);

  /** 花束の画面（S-05b）の、欄の並びと文章です。 */
  static final FieldTexts BOUQUET_TEXTS =
      textsOf(BOUQUET_NAME, PRICE, COMPOSITION, ITEM, QUANTITY, SALE_STATUS);

  private final String field;
  private final String label;

  ProductField(String field, String label) {
    this.field = field;
    this.label = label;
  }

  private static FieldTexts textsOf(ProductField... fields) {
    List<ProductField> all = List.of(fields);
    return new FieldTexts(
        all.stream().map(one -> one.field).toList(),
        error ->
            all.stream()
                .filter(one -> one.field.equals(error.field()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("知らない欄です：" + error.field()))
                .messageOf(error));
  }

  private String messageOf(FieldError error) {
    return switch (this) {
      case ITEM -> error.reason() == FieldReason.EMPTY ? "単品を選んでください。" : "単品を選び直してください。";
      case SALE_STATUS -> "販売中か販売停止を選んでください。";
      case COMPOSITION ->
          error.reason() == FieldReason.EMPTY
              ? "単品を 1 つ以上選んでください。"
              : "使う単品は " + Limits.COMPOSITION_ROWS + " 行までにしてください。";
      case ITEM_NAME, BOUQUET_NAME, SUPPLIER_NAME -> textMessage(error.reason());
      default -> numberMessage(error);
    };
  }

  private String textMessage(FieldReason reason) {
    return switch (reason) {
      case EMPTY -> emptyMessage();
      case TOO_LONG -> Limits.NAME_LENGTH + " 文字以内で入力してください。";
      case DUPLICATE -> "同じ名前の" + (this == ITEM_NAME ? "単品" : "花束") + "が、すでに登録されています。";
      default -> "使えない文字が入っています。入力し直してください。";
    };
  }

  private String numberMessage(FieldError error) {
    if (error.reason() == FieldReason.EMPTY) {
      return emptyMessage();
    }
    // 上限を超えたときだけ、上限の値が付いてくる
    return Stream.ofNullable(error.detail())
        .map(max -> "%,d 以下の整数を入力してください。".formatted(Integer.parseInt(max)))
        .findFirst()
        .orElse((this == LEAD_TIME_DAYS ? 0 : 1) + " 以上の整数を入力してください。");
  }

  private String emptyMessage() {
    return label + "を入力してください。";
  }
}
