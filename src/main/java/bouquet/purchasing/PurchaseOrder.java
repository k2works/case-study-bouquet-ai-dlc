package bouquet.purchasing;

import bouquet.purchasing.calculation.PurchaseState;
import java.time.Instant;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/**
 * 発注 1 件。保存した状態（pending、received、cancelled）をそのまま持つ。
 *
 * <p>仕入先の名前と連絡先、購入単位数は、記録したときの控えである（BR21.5）。送信ごとの番号は、画面へ出さない。
 */
public record PurchaseOrder(
    String purchaseNumber,
    String itemCode,
    String supplierId,
    String supplierName,
    String supplierContact,
    int purchaseUnit,
    int requiredQuantity,
    int orderedQuantity,
    LocalDate orderedDate,
    LocalDate expectedArrivalDate,
    String status,
    @Nullable LocalDate receivedDate,
    @Nullable Integer receivedQuantity,
    @Nullable String lotId,
    @Nullable String submissionKey,
    @Nullable String receiveSubmissionKey,
    int version,
    String createdBy,
    String updatedBy,
    Instant updatedAt) {

  /** 今日から見た状態。入荷待ちは、入荷予定日が今日より前なら未入荷になる。 */
  public PurchaseState stateOn(LocalDate today) {
    return PurchaseState.of(status, expectedArrivalDate, today);
  }

  public boolean isPending() {
    return "pending".equals(status);
  }
}
