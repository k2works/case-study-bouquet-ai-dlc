package com.bouquet.staffconsole;

import com.bouquet.shared.FieldError;
import com.bouquet.shared.FieldReason;
import com.bouquet.web.FieldErrors;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * 使う単品の表の、表の上に出す誤りと、行の中の欄の誤りです（NFR2.9）。
 *
 * <p>行の番号は、サーバーが画面を作ったときの番号です。JavaScript が行を外しても、誤りと欄の結び付きは変わりません。
 */
public record RowErrors(FieldErrors errors) {

  static final RowErrors NONE = new RowErrors(FieldErrors.none(ProductField.BOUQUET_TEXTS));

  private static final String COMPOSITION = "composition";
  private static final String ITEM_ID = "itemId";

  /** 表の上に出す誤りです。表全体の誤りか、同じ単品の知らせを単品ごとに 1 つ出します。 */
  public List<Cell> above() {
    List<String> texts =
        Stream.concat(
                Stream.ofNullable(errors.get(COMPOSITION)),
                repeatedItems().stream().map(this::repeatedText))
            .toList();
    return IntStream.range(0, texts.size())
        .mapToObj(index -> new Cell(texts.get(index), aboveId(index)))
        .toList();
  }

  /** 行の中の欄の誤りです。文章を表の上に出すときは、文章を null にします。誤りがなければ null です。 */
  public Cell at(int row, String field) {
    if (isForWholeTable(row, field)) {
      return new Cell(null, aboveId(0));
    }
    return errors.inScreenOrder().stream()
        .filter(error -> isAt(error, row, field))
        .findFirst()
        .map(error ->
            error.reason() == FieldReason.DUPLICATE
                ? new Cell(null, aboveId(repeatedItems().indexOf(error.detail())))
                : new Cell(errors.textOf(error), "line-" + row + "-" + field + "-error"))
        .orElse(null);
  }

  /** 画面を開いたときに、キーボードの位置を移す欄かどうかです。 */
  public boolean isFirst(int row, String field) {
    return errors.isFirst(COMPOSITION)
        ? isForWholeTable(row, field)
        : errors.inScreenOrder().stream().limit(1).anyMatch(error -> isAt(error, row, field));
  }

  /** 表全体の誤りは、最初の行の単品の欄と結び付けます。 */
  private boolean isForWholeTable(int row, String field) {
    return row == 0 && ITEM_ID.equals(field) && errors.get(COMPOSITION) != null;
  }

  private List<String> repeatedItems() {
    return repeated().map(FieldError::detail).distinct().toList();
  }

  private String repeatedText(String itemName) {
    long rows = 1 + repeated().filter(error -> itemName.equals(error.detail())).count();
    return itemName + "が " + rows + " 行あります。1 行にまとめてください。";
  }

  private Stream<FieldError> repeated() {
    return errors.inScreenOrder().stream()
        .filter(error -> error.row() != null && error.reason() == FieldReason.DUPLICATE);
  }

  private static boolean isAt(FieldError error, int row, String field) {
    return error.row() != null && error.row() == row && error.field().equals(field);
  }

  private static String aboveId(int index) {
    return "composition-error-" + index;
  }

  /**
   * 誤りの文章と、欄から結び付ける id です。
   *
   * @param text 欄の下に出す文章。表の上に出しているときは null
   */
  public record Cell(String text, String id) {}
}
