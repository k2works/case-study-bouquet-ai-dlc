package com.bouquet.shared;

/**
 * 入力の誤り 1 件です（契約 C0）。入力された値は入れません。
 *
 * @param field 項目の名前
 * @param row 繰り返しの行の番号（0 から）。行の中の項目でなければ null
 * @param detail 画面の文章に使う値。なければ null
 */
public record FieldError(String field, Integer row, FieldReason reason, String detail) {

  public FieldError(String field, FieldReason reason) {
    this(field, null, reason, null);
  }
}
