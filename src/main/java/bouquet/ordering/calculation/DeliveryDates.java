package bouquet.ordering.calculation;

import java.time.LocalDate;

/**
 * 届け日と出荷日の換算と範囲（BR30.1）。保存を知らない。今日は、日本時間の日付として引数で受ける。
 *
 * <p>届け日は、今日 + 2 日から今日 + 90 日。出荷日は届け日の前日。
 */
public final class DeliveryDates {
  private DeliveryDates() {}

  /** 選べる最初の届け日。 */
  public static LocalDate earliest(LocalDate today) {
    return today.plusDays(OrderLimits.DELIVERY_MIN_DAYS);
  }

  /** 選べる最後の届け日。 */
  public static LocalDate latest(LocalDate today) {
    return today.plusDays(OrderLimits.DELIVERY_MAX_DAYS);
  }

  /** 範囲の中の届け日か。両端を含む。 */
  public static boolean isInRange(LocalDate today, LocalDate deliveryDate) {
    return !deliveryDate.isBefore(earliest(today)) && !deliveryDate.isAfter(latest(today));
  }

  /** 範囲の外の届け日を断るときの文言。 */
  public static String rangeMessage(LocalDate today) {
    var format = java.time.format.DateTimeFormatter.ofPattern("M月d日");
    return "お届け日は %s から %s の間で選んでください。"
        .formatted(earliest(today).format(format), latest(today).format(format));
  }

  /** 届け日の前日が、出荷日。 */
  public static LocalDate shipDateOf(LocalDate deliveryDate) {
    return deliveryDate.minusDays(1);
  }

  /** 出荷日の翌日が、届け日。 */
  public static LocalDate deliveryDateOf(LocalDate shipDate) {
    return shipDate.plusDays(1);
  }
}
