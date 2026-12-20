package com.bouquet.staffconsole;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.catalog.screen.BouquetRegistration.Line;
import com.bouquet.shared.FieldError;
import com.bouquet.shared.FieldReason;
import com.bouquet.shared.Result;
import com.bouquet.web.FieldErrors;
import com.bouquet.web.FieldTexts;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.web.servlet.ModelAndView;

/** 商品の欄と行の誤りの文章と、出す所を確かめます（rules.md の「入力の誤りの文章」、NFR2.9）。 */
@Tag("u3")
class ProductFieldsTest {

  @ParameterizedTest
  @CsvSource({
    "name, EMPTY, , 単品名を入力してください。",
    "name, TOO_LONG, 101, 100 文字以内で入力してください。",
    "name, FORMAT, , 使えない文字が入っています。入力し直してください。",
    "name, DUPLICATE, , 同じ名前の単品が、すでに登録されています。",
    "shelfLifeDays, EMPTY, , 品質維持日数を入力してください。",
    "shelfLifeDays, FORMAT, , 1 以上の整数を入力してください。",
    "shelfLifeDays, OUT_OF_RANGE, 365, 365 以下の整数を入力してください。",
    "purchaseUnit, EMPTY, , 購入単位を入力してください。",
    "purchaseUnit, OUT_OF_RANGE, , 1 以上の整数を入力してください。",
    "purchaseUnit, OUT_OF_RANGE, 9999, '9,999 以下の整数を入力してください。'",
    "leadTimeDays, EMPTY, , リードタイムを入力してください。",
    "leadTimeDays, FORMAT, , 0 以上の整数を入力してください。",
    "leadTimeDays, OUT_OF_RANGE, , 0 以上の整数を入力してください。",
    "supplierName, EMPTY, , 仕入先を入力してください。",
    "supplierName, TOO_LONG, 101, 100 文字以内で入力してください。",
    "supplierName, FORMAT, , 使えない文字が入っています。入力し直してください。"
  })
  void 単品の欄の文章(String field, FieldReason reason, String detail, String text) {
    assertThat(
            errors(ProductField.ITEM_TEXTS, new FieldError(field, null, reason, detail)).get(field))
        .isEqualTo(text);
  }

  @ParameterizedTest
  @CsvSource({
    "name, EMPTY, , 花束の名前を入力してください。",
    "name, DUPLICATE, , 同じ名前の花束が、すでに登録されています。",
    "price, EMPTY, , 価格を入力してください。",
    "price, FORMAT, , 1 以上の整数を入力してください。",
    "price, OUT_OF_RANGE, 9999999, '9,999,999 以下の整数を入力してください。'",
    "saleStatus, FORMAT, , 販売中か販売停止を選んでください。",
    "composition, EMPTY, , 単品を 1 つ以上選んでください。",
    "composition, TOO_LONG, 51, 使う単品は 50 行までにしてください。"
  })
  void 花束の欄の文章(String field, FieldReason reason, String detail, String text) {
    assertThat(
            errors(ProductField.BOUQUET_TEXTS, new FieldError(field, null, reason, detail))
                .get(field))
        .isEqualTo(text);
  }

  @ParameterizedTest
  @CsvSource({
    "itemId, EMPTY, , 単品を選んでください。",
    "itemId, FORMAT, , 単品を選び直してください。",
    "quantity, EMPTY, , 数量を入力してください。",
    "quantity, FORMAT, , 1 以上の整数を入力してください。",
    "quantity, OUT_OF_RANGE, 9999, '9,999 以下の整数を入力してください。'"
  })
  void 行の欄の文章は_行の番号の付いた_id_で結び付く(String field, FieldReason reason, String detail, String text) {
    RowErrors rows = rowErrors(new FieldError(field, 2, reason, detail));

    assertThat(rows.at(2, field)).isEqualTo(new RowErrors.Cell(text, "line-2-" + field + "-error"));
    assertThat(rows.at(1, field)).isNull();
    assertThat(rows.above()).isEmpty();
    assertThat(rows.isFirst(2, field)).isTrue();
  }

  @Test
  void 同じ単品の文章は_単品ごとに_1_回だけ表の上に出し_重なった欄と結び付ける() {
    RowErrors rows =
        rowErrors(
            new FieldError("itemId", 4, FieldReason.DUPLICATE, "赤バラ"),
            new FieldError("itemId", 3, FieldReason.DUPLICATE, "カスミソウ"),
            new FieldError("itemId", 2, FieldReason.DUPLICATE, "赤バラ"));

    assertThat(rows.above())
        .containsExactly(
            new RowErrors.Cell("赤バラが 3 行あります。1 行にまとめてください。", "composition-error-0"),
            new RowErrors.Cell("カスミソウが 2 行あります。1 行にまとめてください。", "composition-error-1"));
    assertThat(rows.at(2, "itemId")).isEqualTo(new RowErrors.Cell(null, "composition-error-0"));
    assertThat(rows.at(3, "itemId")).isEqualTo(new RowErrors.Cell(null, "composition-error-1"));
    assertThat(rows.at(4, "itemId")).isEqualTo(new RowErrors.Cell(null, "composition-error-0"));
    assertThat(rows.isFirst(2, "itemId")).isTrue();
    assertThat(rows.isFirst(3, "itemId")).isFalse();
  }

  @Test
  void 表全体の誤りは_表の上に出し_最初の行の単品の欄と結び付ける() {
    RowErrors rows = rowErrors(new FieldError("composition", FieldReason.EMPTY));

    assertThat(rows.above())
        .containsExactly(new RowErrors.Cell("単品を 1 つ以上選んでください。", "composition-error-0"));
    assertThat(rows.at(0, "itemId")).isEqualTo(new RowErrors.Cell(null, "composition-error-0"));
    assertThat(rows.at(1, "itemId")).isNull();
    assertThat(rows.isFirst(0, "itemId")).isTrue();
  }

  @Test
  void 最初の誤りは_返された順ではなく_画面の上からの順で決まる() {
    FieldErrors errors =
        errors(
            ProductField.BOUQUET_TEXTS,
            new FieldError("saleStatus", FieldReason.FORMAT),
            new FieldError("itemId", 5, FieldReason.FORMAT, null),
            new FieldError("quantity", 1, FieldReason.EMPTY, null),
            new FieldError("price", FieldReason.EMPTY));

    assertThat(errors.inScreenOrder())
        .extracting(FieldError::field)
        .containsExactly("price", "quantity", "itemId", "saleStatus");
    assertThat(errors.isFirst("price")).isTrue();
  }

  @Test
  void 使う単品の行がなければ_空の_1_行を出す() {
    assertThat(new BouquetRows(List.of(), -1).orOneEmpty().lines())
        .containsExactly(new Line("", ""));
  }

  private static RowErrors rowErrors(FieldError... errors) {
    return new RowErrors(errors(ProductField.BOUQUET_TEXTS, errors));
  }

  private static FieldErrors errors(FieldTexts texts, FieldError... errors) {
    return (FieldErrors)
        FieldErrors.show(Result.invalid(List.of(errors)), texts, new ModelAndView("form"))
            .getModel()
            .get("fieldErrors");
  }
}
