package com.example.bouquet.shared;

import java.util.OptionalInt;

/**
 * 入力の誤り。示す文は持たず、画面が種類から作る（CT1）。
 *
 * @param field 欄の名前
 * @param row 並びの中の誤りのときの、先頭を 0 とした行の番号。並びでなければ空
 * @param kind 誤りの種類
 * @param limit 文字数の下限や上限。ない種類では空
 */
public record FieldError(String field, OptionalInt row, Kind kind, OptionalInt limit) {

  /** 誤りの種類。 */
  public enum Kind {
    /** 必ず入れる欄が空。 */
    REQUIRED,
    /** 決めた文字数より短い。 */
    TOO_SHORT,
    /** 0 以上の整数でない。 */
    NOT_NON_NEGATIVE_INTEGER,
    /** 選べる範囲の外。 */
    OUT_OF_RANGE,
    /** 今日より後の日付。 */
    FUTURE_DATE,
    /** 前の行と同じ日付。 */
    DUPLICATE_DATE,
    /** 今日より前の日付。 */
    PAST_DATE,
    /** 行の番号の入荷予定が、もうない。 */
    ARRIVAL_GONE
  }

  /** 必ず入れる欄が空のときの誤り。 */
  public static FieldError required(String field) {
    return new FieldError(field, OptionalInt.empty(), Kind.REQUIRED, OptionalInt.empty());
  }

  /** 選べる範囲の外のときの誤り。 */
  public static FieldError outOfRange(String field) {
    return new FieldError(field, OptionalInt.empty(), Kind.OUT_OF_RANGE, OptionalInt.empty());
  }

  /** 決めた文字数より短いときの誤り。 */
  public static FieldError tooShort(String field, int limit) {
    return new FieldError(field, OptionalInt.empty(), Kind.TOO_SHORT, OptionalInt.of(limit));
  }

  /** 0 以上の整数でないときの誤り。 */
  public static FieldError notNonNegativeInteger(String field) {
    return new FieldError(
        field, OptionalInt.empty(), Kind.NOT_NON_NEGATIVE_INTEGER, OptionalInt.empty());
  }

  /** 今日より後の日付のときの誤り。 */
  public static FieldError futureDate(String field) {
    return new FieldError(field, OptionalInt.empty(), Kind.FUTURE_DATE, OptionalInt.empty());
  }

  /** 並びの中の、1 つの行の誤り。 */
  public static FieldError inRow(int row, String field, Kind kind) {
    return new FieldError(field, OptionalInt.of(row), kind, OptionalInt.empty());
  }
}
