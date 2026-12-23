package com.bouquet.ordering.screen;

import com.bouquet.shared.RefusalReason;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * 受注の詳細です（S-11、BR20.1、BR20.2）。受注スタッフだけが読みます。注文したときに写した内容です。
 *
 * @param channel 受付方法の名前。WEB または 電話
 * @param message お届けメッセージ。なければ null
 * @param cancelledAt 取り消した日時。取消のときだけ
 * @param cancelledByName 取り消した時点のスタッフの氏名の写し。取消のときだけ
 * @param cancellable 今日、取り消せるか
 * @param cancelRefusal 取り消せないときの理由（ALREADY_UPDATED か CANCEL_TOO_LATE）。取り消せるなら null
 */
public record OrderDetail(
    OrderNumber orderNumber,
    String channel,
    OrderStatus status,
    OffsetDateTime receivedAt,
    String ordererName,
    String ordererPhone,
    String bouquetName,
    int price,
    List<Line> composition,
    LocalDate deliveryDate,
    LocalDate shippingDate,
    Recipient recipient,
    String message,
    OffsetDateTime cancelledAt,
    String cancelledByName,
    boolean cancellable,
    RefusalReason cancelRefusal) {

  public OrderDetail {
    composition = List.copyOf(composition);
  }

  /** 今日の日付で、取り消せるかと、取り消せない理由を決め直します（BR21.1）。 */
  public OrderDetail judgedOn(LocalDate today) {
    RefusalReason refusal =
        status == OrderStatus.CANCELLED
            ? RefusalReason.ALREADY_UPDATED
            : (today.isBefore(shippingDate) ? null : RefusalReason.CANCEL_TOO_LATE);
    return new OrderDetail(
        orderNumber,
        channel,
        status,
        receivedAt,
        ordererName,
        ordererPhone,
        bouquetName,
        price,
        composition,
        deliveryDate,
        shippingDate,
        recipient,
        message,
        cancelledAt,
        cancelledByName,
        refusal == null,
        refusal);
  }

  @Override
  public String toString() {
    return "OrderDetail[***]";
  }

  /** 注文したときの構成の 1 行です。 */
  public record Line(String itemName, int quantity) {}
}
