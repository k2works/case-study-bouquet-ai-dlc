package com.bouquet.inventory.internal;

import com.bouquet.shared.InputCheck;
import java.time.LocalDate;

/** 検査で使う、日付の読み取りです。 */
final class Dates {

  private Dates() {}

  /**
   * 日付を読みます。空か形の誤りがあれば、その行の誤りに加えて、null を返します。
   *
   * @param all 誤りを集める全体。誤りが増えたかを知るために使う
   * @param inRow 誤りを加える、行の中の検査
   */
  static LocalDate valid(InputCheck all, InputCheck inRow, String field, String text) {
    int before = all.errorCount();
    LocalDate date = inRow.date(field, text);
    return all.errorCount() == before ? date : null;
  }
}
