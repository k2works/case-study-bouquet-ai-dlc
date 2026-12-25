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
    ARRIVAL_GONE,
    /** 1 以上の整数でない。U3 で足した。 */
    NOT_POSITIVE_INTEGER,
    /** 決めた文字数より長い。 */
    TOO_LONG,
    /** ほかの花材と同じ名前。 */
    DUPLICATE_NAME,
    /** 構成の行が 1 つもない。 */
    EMPTY_RECIPE,
    /** 前の行と同じ花材。 */
    DUPLICATE_MATERIAL,
    /** 選んだ花材が、今ない。 */
    UNKNOWN_MATERIAL,
    /** 写真が JPEG、PNG、WebP のどれでもない。 */
    PHOTO_FORMAT,
    /** 写真のバイト数か画素数が上限を超える。 */
    PHOTO_TOO_LARGE,
    /** 写真を画像として読めない。 */
    PHOTO_UNREADABLE,
    /** 形が違うか、使えない文字が入っている。U4 で足した（SD23）。 */
    BAD_FORMAT
  }

  /** 写真の欄の名前。 */
  public static final String PHOTO = "photo";

  /** 必ず入れる欄が空のときの誤り。 */
  public static FieldError required(String field) {
    return new FieldError(field, OptionalInt.empty(), Kind.REQUIRED, OptionalInt.empty());
  }

  /** 1 以上の整数でないときの誤り。 */
  public static FieldError notPositiveInteger(String field) {
    return new FieldError(
        field, OptionalInt.empty(), Kind.NOT_POSITIVE_INTEGER, OptionalInt.empty());
  }

  /** 決めた文字数より長いときの誤り。 */
  public static FieldError tooLong(String field, int limit) {
    return new FieldError(field, OptionalInt.empty(), Kind.TOO_LONG, OptionalInt.of(limit));
  }

  /** ほかの花材と同じ名前のときの誤り。 */
  public static FieldError duplicateName(String field) {
    return new FieldError(field, OptionalInt.empty(), Kind.DUPLICATE_NAME, OptionalInt.empty());
  }

  /** 構成の行が 1 つもないときの誤り。 */
  public static FieldError emptyRecipe(String field) {
    return new FieldError(field, OptionalInt.empty(), Kind.EMPTY_RECIPE, OptionalInt.empty());
  }

  /** 写真の形式が違うときの誤り。 */
  public static FieldError photoFormat() {
    return new FieldError(PHOTO, OptionalInt.empty(), Kind.PHOTO_FORMAT, OptionalInt.empty());
  }

  /** 写真のバイト数か画素数が上限を超えるときの誤り。上限の値で見分ける。 */
  public static FieldError photoTooLarge(int limit) {
    return new FieldError(PHOTO, OptionalInt.empty(), Kind.PHOTO_TOO_LARGE, OptionalInt.of(limit));
  }

  /** 写真を画像として読めないときの誤り。 */
  public static FieldError photoUnreadable() {
    return new FieldError(PHOTO, OptionalInt.empty(), Kind.PHOTO_UNREADABLE, OptionalInt.empty());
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

  /** 形が違うか、使えない文字が入っているときの誤り（BR23.2 から BR23.4）。 */
  public static FieldError badFormat(String field) {
    return new FieldError(field, OptionalInt.empty(), Kind.BAD_FORMAT, OptionalInt.empty());
  }

  /** 並びの中の、1 つの行の誤り。 */
  public static FieldError inRow(int row, String field, Kind kind) {
    return new FieldError(field, OptionalInt.of(row), kind, OptionalInt.empty());
  }
}
