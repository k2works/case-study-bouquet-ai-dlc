package com.bouquet.staffconsole;

import com.bouquet.shared.FieldError;
import com.bouquet.web.FieldErrors;
import java.util.List;

/**
 * 在庫と入荷予定の画面の、欄ごとの誤りです。行の中の欄は、サーバーが画面を作ったときの行の番号で結び付けます（NFR2.9）。
 *
 * @param errors 画面に出す誤り
 */
public record StockErrors(FieldErrors errors) {

  static final StockErrors NONE = new StockErrors(FieldErrors.none(StockField.TEXTS));

  /** 行の中でない欄（数えた日）の誤りの文章です。誤りがなければ null です。 */
  public String get(String field) {
    return errors.get(field);
  }

  /** 画面を開いたときに、キーボードの位置を移す、行の外の欄かどうかです。 */
  public boolean isFirst(String field) {
    return errors.isFirst(field);
  }

  /** 画面を開いたときに、キーボードの位置を移す、行の中の欄かどうかです。 */
  public boolean isFirst(int row, String field) {
    List<FieldError> all = errors.inScreenOrder();
    return !all.isEmpty() && isAt(all.getFirst(), row, field);
  }

  /** 行の中の欄の誤りです。誤りがなければ null です。 */
  public Cell at(String kind, int row, String field) {
    return errors.inScreenOrder().stream()
        .filter(error -> isAt(error, row, field))
        .findFirst()
        .map(error -> new Cell(errors.textOf(error), idOf(kind, row, field)))
        .orElse(null);
  }

  private static boolean isAt(FieldError error, int row, String field) {
    return error.row() != null && error.row() == row && error.field().equals(field);
  }

  private static String idOf(String kind, int row, String field) {
    return kind + "-" + row + "-" + field + "-error";
  }

  /** 誤りの文章と、欄から結び付ける id です。 */
  public record Cell(String text, String id) {}
}
