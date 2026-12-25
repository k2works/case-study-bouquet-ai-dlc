package bouquet.ordering.calculation;

import java.time.LocalDate;
import java.util.List;

/**
 * 届け日の変更の決まり（BR36.1 から BR37.2）。保存、画面、時計を知らない。今日は、日本時間の日付として引数で受ける。
 *
 * <p>範囲と出荷日の換算は {@link DeliveryDates} が持ち、ここでは重ねて持たない。
 */
public final class DeliveryChangeRules {
  public static final String TRANSITION_NOT_ALLOWED = "transition-not-allowed";
  public static final String OUT_OF_RANGE = "out-of-range";
  public static final String INVALID_INPUT = "invalid-input";
  public static final String MATERIALS_NOT_AVAILABLE = "materials-not-available";

  private DeliveryChangeRules() {}

  /**
   * 判定の前の確かめ。状態、同じ日、範囲の順に確かめ、どれにも当たらなければ CHANGEABLE（材料の判定が要る）を返す。
   *
   * @param status 受注の今の状態
   * @param today 日本時間の今日
   * @param currentDelivery 今の届け日
   * @param newDelivery 新しい届け日
   */
  public static DeliveryChangeOutcome precheck(
      String status, LocalDate today, LocalDate currentDelivery, LocalDate newDelivery) {
    if (!status.equals(OrderStates.ACCEPTED)) {
      return DeliveryChangeOutcome.NOT_ACCEPTED;
    }
    if (newDelivery.equals(currentDelivery)) {
      return DeliveryChangeOutcome.SAME_DATE;
    }
    if (!DeliveryDates.isInRange(today, newDelivery)) {
      return DeliveryChangeOutcome.OUT_OF_RANGE;
    }
    return DeliveryChangeOutcome.CHANGEABLE;
  }

  /** 材料の判定の結果から、種類を決める。 */
  public static DeliveryChangeOutcome judged(boolean isAcceptable) {
    return isAcceptable ? DeliveryChangeOutcome.CHANGEABLE : DeliveryChangeOutcome.NOT_CHANGEABLE;
  }

  /** 調べた結果の種類に当たる、確定の断りの理由。変更できる（CHANGEABLE）なら断らないので null。 */
  public static String refusalOf(DeliveryChangeOutcome outcome) {
    return switch (outcome) {
      case NOT_ACCEPTED -> TRANSITION_NOT_ALLOWED;
      case OUT_OF_RANGE -> OUT_OF_RANGE;
      case SAME_DATE -> INVALID_INPUT;
      case NOT_CHANGEABLE -> MATERIALS_NOT_AVAILABLE;
      case CHANGEABLE -> null;
    };
  }

  /**
   * 近い日。受けられる届け日から今の届け日を除き、希望の日に近い順に最大 {@link OrderLimits#NEAREST_COUNT} 日を返す。 {@link NearestDates}
   * は変えない。
   */
  public static List<LocalDate> nearDates(
      LocalDate chosen, LocalDate currentDelivery, List<LocalDate> acceptable) {
    var candidates = acceptable.stream().filter(date -> !date.equals(currentDelivery)).toList();
    return NearestDates.nearest(chosen, candidates, OrderLimits.NEAREST_COUNT);
  }

  /** 履歴の 1 行の、鎖の確かめに使う部分。 */
  public record Link(int changeNo, LocalDate previous, LocalDate next) {}

  /** 1 つの受注の履歴（通し番号の順）が、1 から欠けずに続き、前の日が前回の新しい日と同じか。 */
  public static boolean isChainIntact(List<Link> links) {
    var expectedNo = 1;
    LocalDate before = null;
    for (var link : links) {
      if (link.changeNo() != expectedNo || (before != null && !link.previous().equals(before))) {
        return false;
      }
      expectedNo++;
      before = link.next();
    }
    return true;
  }
}
