package bouquet.ordering;

import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/**
 * 注文の確定の入力（C3 が送る）。画面が受け取った値のままで、確かめは受け付ける側が行う。
 *
 * @param submissionKey 確定の画面を開くたびに決める、推測できない送信ごとの番号（100 文字まで）
 */
public record OrderRequest(
    String submissionKey,
    String productCode,
    @Nullable LocalDate deliveryDate,
    String recipientName,
    String recipientAddress,
    String recipientPhone,
    String senderName,
    String message) {}
