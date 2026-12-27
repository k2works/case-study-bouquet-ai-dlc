package bouquet.ordering.calculation;

import java.time.LocalDate;

/**
 * 受注の個人情報を読める期間（BR45.1）。数え始めの日と、まだ読める最後の日。
 *
 * @param countFrom 数え始めの日（出荷済みは出荷した日、ほかは届け日）
 * @param lastReadable まだ読める最後の日（数え始めの日の 1 年後。2 月 29 日は翌年の 2 月 28 日）
 */
public record RetentionPeriod(LocalDate countFrom, LocalDate lastReadable) {
  /** 今日（日本時間）が、まだ読める最後の日より後なら、消す対象。 */
  public boolean isExpiredOn(LocalDate today) {
    return today.isAfter(lastReadable);
  }
}
