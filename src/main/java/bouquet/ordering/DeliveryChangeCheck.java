package bouquet.ordering;

import bouquet.ordering.calculation.DeliveryChangeOutcome;
import bouquet.stockplanning.calculation.ShipJudgement.Blocker;
import java.time.LocalDate;
import java.util.List;

/**
 * 届け日を変えられるかの調べの結果（BR36.2、BR36.3）。拒みではなく、結果の種類で返す。
 *
 * @param outcome 結果の種類
 * @param status 調べたときの受注の状態
 * @param currentDeliveryDate 調べたときの今の届け日
 * @param newDeliveryDate 調べた新しい届け日
 * @param orderVersion 調べたときの受注の版。確定の操作が送り返す
 * @param blockers 受けられない原因の不足。変えられないとき（NOT_CHANGEABLE）だけ入る
 * @param nearDates 変更できる近い日。最大 3 つ。変えられないときだけ入る
 */
public record DeliveryChangeCheck(
    DeliveryChangeOutcome outcome,
    String status,
    LocalDate currentDeliveryDate,
    LocalDate newDeliveryDate,
    int orderVersion,
    List<Blocker> blockers,
    List<NearDate> nearDates) {}
