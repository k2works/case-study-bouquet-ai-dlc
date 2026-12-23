package bouquet.purchasing.calculation;

import java.time.LocalDate;

/** 余りと入荷の差、入荷直後の期限切れの判定（BR24.5、BR24.7、BR28.1）。 */
public final class Differences {
  private Differences() {}

  /** 余り。発注する本数 − 必要な本数。 */
  public static int surplus(int ordered, int required) {
    return ordered - required;
  }

  public static String surplusText(int surplus) {
    return surplus > 0 ? "余り %d 本".formatted(surplus) : "余りなし";
  }

  /** 予定との差。同じなら空。 */
  public static String receiptText(int received, int ordered) {
    if (received < ordered) {
      return "%d 本少ない".formatted(ordered - received);
    }
    return received > ordered ? "%d 本多い".formatted(received - ordered) : "";
  }

  /** 入荷した日 + 品質維持可能日数が今日より前か。ちょうど今日が期限なら、まだ過ぎていない。 */
  public static boolean isExpiredOnArrival(
      LocalDate receivedDate, int shelfLifeDays, LocalDate today) {
    return receivedDate.plusDays(shelfLifeDays).isBefore(today);
  }
}
