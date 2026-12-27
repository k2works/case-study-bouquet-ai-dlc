package bouquet.ordering.calculation;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * 受注の個人情報の期限の日（BR45.1、AC9.2.1、AC9.2.6）。保存と時計を知らない。今日は引数で受ける。
 *
 * <p>期限の判定は、ここ 1 か所にする。出荷済みは出荷した日から、受付済み、結束済み、出荷できず、取り消しは届け日から数える。 出荷できずは、出荷できずにした日ではなく届け日から数える。
 */
public final class RetentionCutoff {
  /** 業務の日付の基準になる時刻帯。入れ物の時刻帯に頼らない。 */
  public static final ZoneId JAPAN = ZoneId.of("Asia/Tokyo");

  private RetentionCutoff() {}

  /** 状態と日付から、期間を決める。出荷済みで出荷した日がなければ受け付けない。 */
  public static RetentionPeriod periodOf(
      String status, LocalDate shippedOn, LocalDate deliveryDate) {
    if (!OrderStates.ALL.contains(status)) {
      throw new IllegalArgumentException("知らない状態です: " + status);
    }
    LocalDate countFrom;
    if (OrderStates.SHIPPED.equals(status)) {
      if (shippedOn == null) {
        throw new IllegalArgumentException("出荷済みなのに、出荷した日がありません。");
      }
      countFrom = shippedOn;
    } else {
      countFrom = deliveryDate;
    }
    return new RetentionPeriod(countFrom, countFrom.plusYears(1));
  }

  /** 今日が、まだ読める最後の日より後なら、対象。 */
  public static boolean isExpired(
      LocalDate today, String status, LocalDate shippedOn, LocalDate deliveryDate) {
    return periodOf(status, shippedOn, deliveryDate).isExpiredOn(today);
  }

  /**
   * 選び出しに使う境目の日。数え始めの日がこの日以前の受注が、対象。
   *
   * <p>1 件ごとの判定（{@link #isExpired}）と、どの日でも同じ答えになる最大の日。
   */
  public static LocalDate latestExpiredCountDate(LocalDate today) {
    var candidate = today.minusYears(1);
    while (!candidate.plusYears(1).isBefore(today)) {
      candidate = candidate.minusDays(1);
    }
    return candidate;
  }

  /** 日本時間の今日。 */
  public static LocalDate japanToday(Instant now) {
    return LocalDate.ofInstant(now, JAPAN);
  }
}
