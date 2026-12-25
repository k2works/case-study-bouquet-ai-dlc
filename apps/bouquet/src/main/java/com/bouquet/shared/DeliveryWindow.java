package com.bouquet.shared;

import java.time.LocalDate;
import java.util.Optional;

/**
 * 選べる届け日の範囲です（BR17.1）。両端の日を含みます。
 *
 * <p>最短の日は、花材がそろう日の翌日です。最長の日は、今日から {@link Limits#DELIVERY_DAYS} 日後です。日数の足し算は、花材がそろう日を求める Catalog
 * だけが行います（ADR-005）。ここで足すのは、その翌日と、今日からの日数だけです。
 *
 * @param earliest 最短の日
 * @param latest 最長の日
 */
public record DeliveryWindow(LocalDate earliest, LocalDate latest) {

  /**
   * 範囲を求めます。
   *
   * @param materialsArriveOn 今日発注した場合に、花材がすべてそろう日
   * @param today 操作の初めに 1 回だけ求めた、日本時間の今日
   */
  public static DeliveryWindow of(LocalDate materialsArriveOn, LocalDate today) {
    return new DeliveryWindow(materialsArriveOn.plusDays(1), today.plusDays(Limits.DELIVERY_DAYS));
  }

  /** 選べる日が 1 日もないか（BR17.5）。 */
  public boolean isEmpty() {
    return earliest.isAfter(latest);
  }

  /**
   * 届け日を範囲に照らします。範囲の中なら空です。
   *
   * <p>範囲が空なら、どの日も NO_WINDOW です。範囲の外の TOO_EARLY、TOO_LATE と見分けます（BR17.5、BR38.3）。
   */
  public Optional<FieldError> check(String field, LocalDate date) {
    if (isEmpty()) {
      return Optional.of(new FieldError(field, FieldReason.NO_WINDOW));
    }
    if (date.isBefore(earliest)) {
      return Optional.of(new FieldError(field, null, FieldReason.TOO_EARLY, earliest.toString()));
    }
    if (date.isAfter(latest)) {
      return Optional.of(new FieldError(field, null, FieldReason.TOO_LATE, latest.toString()));
    }
    return Optional.empty();
  }
}
