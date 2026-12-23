package com.bouquet.ordering.internal;

import com.bouquet.ordering.screen.OrderDraft;
import com.bouquet.ordering.screen.OrderEntry;
import com.bouquet.ordering.screen.Recipient;
import com.bouquet.shared.DeliveryWindow;
import com.bouquet.shared.InputCheck;
import com.bouquet.shared.Limits;
import com.bouquet.shared.Result;
import java.time.LocalDate;
import java.util.function.LongFunction;

/** 注文の入力の検査です。WEB の注文（U4）と電話注文（U8）で同じものを使います（BR17.2、NFR11.11）。 */
final class OrderInputCheck {

  private OrderInputCheck() {}

  /** 4 つの欄とメッセージを、届け日の範囲を除いて、最後まで調べます。誤りがあれば、見つかったものをすべて返します。 */
  static Result<OrderDraft> draft(OrderEntry entry) {
    return draft(entry, null);
  }

  /**
   * 届け日の範囲も含めて、最後まで調べます（BR17.1、BR17.2）。
   *
   * @param windows 花束の番号から、選べる届け日の範囲を読む処理。花束がなければ断りを返す。範囲を調べないときは null
   */
  static Result<OrderDraft> draft(OrderEntry entry, LongFunction<Result<DeliveryWindow>> windows) {
    InputCheck check = new InputCheck();
    long bouquetId = check.id("bouquetId", entry.bouquetId());
    LocalDate deliveryDate = check.date("deliveryDate", entry.deliveryDate());
    if (windows != null && check.errors().isEmpty()) {
      Result<DeliveryWindow> window = windows.apply(bouquetId);
      if (window instanceof Result.Ok<DeliveryWindow>(DeliveryWindow value)) {
        value
            .check("deliveryDate", deliveryDate)
            .ifPresent(error -> check.reject(error.field(), error.reason(), error.detail()));
      } else {
        return window.map(found -> null);
      }
    }
    Recipient recipient =
        new Recipient(
            check.text("recipientName", entry.recipientName(), Limits.NAME_LENGTH),
            check.text("recipientAddress", entry.recipientAddress(), Limits.ADDRESS_LENGTH),
            check.text("recipientPhone", entry.recipientPhone(), Limits.PHONE_LENGTH));
    String message = check.optionalLongText("message", entry.message(), Limits.MESSAGE_LENGTH);
    return check.resultOf(() -> new OrderDraft(bouquetId, deliveryDate, recipient, message));
  }
}
