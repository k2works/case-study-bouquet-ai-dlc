package bouquet.purchasing;

import bouquet.catalog.Item;
import java.time.LocalDate;
import java.util.List;

/**
 * 不足から発注を始めるときの初めの値（BR22.2、BR22.3）。
 *
 * @param isTooLate 発注しても必要な日に間に合わない
 * @param isCapped 必要な本数が上限を超えるため、入れられる最大の本数にした
 * @param openOrders 同じ単品の入荷待ちと未入荷の発注（BR21.8）
 */
public record PurchaseDraft(
    Item item,
    int requiredQuantity,
    LocalDate expectedArrivalDate,
    LocalDate neededDate,
    boolean isTooLate,
    boolean isCapped,
    List<PurchaseOrder> openOrders) {}
