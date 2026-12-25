package bouquet.ordering;

import java.time.Instant;
import java.time.LocalDate;

/**
 * 届け日の変更の履歴の 1 行（BR37.2）。社内だけが読む。受注（{@link Order}）には含めない。個人情報を持たない。
 *
 * @param changeNo 受注ごとの通し番号。1 から
 * @param staffId 変更した担当者の ID。氏名は画面が付ける
 */
public record OrderDeliveryChange(
    String orderNumber,
    int changeNo,
    LocalDate previousDeliveryDate,
    LocalDate newDeliveryDate,
    String staffId,
    Instant changedAt) {}
