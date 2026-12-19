package com.example.bouquet.inventoryprojection.application;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * 1 つの花材の在庫推移（CT8）。
 *
 * @param materialId 花材の番号
 * @param name 花材名
 * @param countedAt 在庫を入力した日時。在庫が未入力なら空
 * @param days 今日からの日ごとの本数。日を飛ばさない
 */
public record MaterialProjection(
    String materialId, String name, Optional<OffsetDateTime> countedAt, List<DayFigure> days) {

  /**
   * 1 日の本数。在庫が未入力なら、見込みと不足は空にする。0 では埋めない（BR7.2）。
   *
   * @param date 日付
   * @param demand 出庫予定
   * @param available 1 日の終わりの見込み。不足があれば 0
   * @param shortage 不足。前の日からの持ち越しを含む
   */
  public record DayFigure(
      LocalDate date, long demand, OptionalLong available, OptionalLong shortage) {}

  /** 在庫を入力してあるか。0 本と入力したときも「はい」になる。 */
  public boolean stockEntered() {
    return countedAt.isPresent();
  }
}
