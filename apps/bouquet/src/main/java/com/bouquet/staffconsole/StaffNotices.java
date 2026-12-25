package com.bouquet.staffconsole;

/** 移った先の画面に一度だけ出す知らせの、種類の印です。入れるのは種類と注文番号だけで、個人情報は入れません。 */
final class StaffNotices {

  /** 電話注文を送り直した結果、先に登録済みの注文を開いたことを知らせます（BR38.6）。 */
  static final String ALREADY_PLACED = "already-placed:";

  private StaffNotices() {}
}
