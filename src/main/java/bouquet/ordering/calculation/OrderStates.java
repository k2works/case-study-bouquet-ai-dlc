package bouquet.ordering.calculation;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 受注の 5 つの状態と、移り変わりの表（K8、BR35.2）。保存を知らない。
 *
 * <p>受付済み → 結束済み（出荷日の当日）、受付済み → 出荷できず（出荷日の当日以降）、受付済み → 取り消し（いつでも）、結束済み → 出荷済み（いつでも）。
 */
public final class OrderStates {
  public static final String ACCEPTED = "accepted";
  public static final String BUNDLED = "bundled";
  public static final String SHIPPED = "shipped";
  public static final String COULD_NOT_SHIP = "could-not-ship";
  public static final String CANCELLED = "cancelled";

  /** 5 つの状態。表示の順。 */
  public static final List<String> ALL =
      List.of(ACCEPTED, BUNDLED, SHIPPED, COULD_NOT_SHIP, CANCELLED);

  private static final Map<String, String> LABELS =
      Map.of(
          ACCEPTED, "受付済み",
          BUNDLED, "結束済み",
          SHIPPED, "出荷済み",
          COULD_NOT_SHIP, "出荷できず",
          CANCELLED, "取り消し");

  private OrderStates() {}

  /** 画面に示す名前。 */
  public static String labelOf(String status) {
    var label = LABELS.get(status);
    if (label == null) {
      throw new IllegalArgumentException("知らない状態です: " + status);
    }
    return label;
  }

  /** 値が 5 つの状態のどれかか。 */
  public static boolean isKnown(String status) {
    return LABELS.containsKey(status);
  }

  /**
   * from から to へ移れるか。日付の条件も確かめる。
   *
   * @param today 日本時間の今日
   * @param shipDate その受注の出荷日
   */
  public static boolean canMove(String from, String to, LocalDate today, LocalDate shipDate) {
    if (from.equals(ACCEPTED) && to.equals(BUNDLED)) {
      return today.equals(shipDate);
    }
    if (from.equals(ACCEPTED) && to.equals(COULD_NOT_SHIP)) {
      return !today.isBefore(shipDate);
    }
    if (from.equals(ACCEPTED) && to.equals(CANCELLED)) {
      return true;
    }
    return from.equals(BUNDLED) && to.equals(SHIPPED);
  }
}
