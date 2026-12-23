package bouquet.purchasing;

import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/**
 * 発注の記録の入力（BR21.1）。
 *
 * @param orderedQuantity 発注する本数。ないときは、切り上げた最小の本数にする（BR21.2）
 * @param submissionKey 送信ごとの番号。確認用のデータの投入だけ、ないことを許す（BR21.10）
 */
public record NewPurchase(
    @Nullable String itemCode,
    @Nullable Integer requiredQuantity,
    @Nullable Integer orderedQuantity,
    @Nullable LocalDate expectedArrivalDate,
    @Nullable String submissionKey) {}
