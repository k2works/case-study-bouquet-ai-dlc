package bouquet.purchasing;

import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/**
 * 入荷の記録の入力（BR24.1）。
 *
 * @param version 画面で読んだ発注の版
 * @param submissionKey 送信ごとの番号（BR24.3）
 */
public record NewReceipt(
    String purchaseNumber,
    int version,
    @Nullable LocalDate receivedDate,
    @Nullable Integer receivedQuantity,
    @Nullable String submissionKey) {}
