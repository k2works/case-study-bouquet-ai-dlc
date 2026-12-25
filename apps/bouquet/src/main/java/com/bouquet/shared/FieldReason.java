package com.bouquet.shared;

/** 入力の誤りの種類です（契約 C0）。 */
public enum FieldReason {
  /** 必須の項目が空。 */
  EMPTY,
  /** 形が違う。 */
  FORMAT,
  /** 値が範囲の外。 */
  OUT_OF_RANGE,
  /** 短すぎる。 */
  TOO_SHORT,
  /** 長すぎる。detail に今の長さを入れる。 */
  TOO_LONG,
  /** ほかと重なっている。 */
  DUPLICATE,
  /** 日付が早すぎる。detail に選べる最初の日（yyyy-MM-dd）を入れる。 */
  TOO_EARLY,
  /** 日付が遅すぎる。detail に選べる最後の日（yyyy-MM-dd）を入れる。 */
  TOO_LATE,
  /** 選べる届け日が 1 日もない花束（BR38.3）。detail はない。 */
  NO_WINDOW
}
