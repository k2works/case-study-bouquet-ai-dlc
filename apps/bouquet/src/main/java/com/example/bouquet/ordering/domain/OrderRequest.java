package com.example.bouquet.ordering.domain;

import com.example.bouquet.shared.FieldError;
import com.example.bouquet.shared.InputText;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 注文の申し込み。個人情報を含むので、文字にしても中身を出さない（BR9.1）。
 *
 * @param bouquetId 選んだ花束の番号
 * @param deliveryDate 届け日。読めない文字や空なら、空
 * @param recipient 届け先
 * @param message お届けメッセージ。なければ空の文字
 * @param customer 注文者
 */
public record OrderRequest(
    String bouquetId,
    Optional<LocalDate> deliveryDate,
    Recipient recipient,
    String message,
    Customer customer) {

  private static final String DELIVERY_DATE = "deliveryDate";

  /** 届いた文字から作る。前後の空白を除く。 */
  public static OrderRequest of(
      String bouquetId,
      String deliveryDate,
      Recipient recipient,
      String message,
      Customer customer) {
    return new OrderRequest(
        InputText.strip(bouquetId),
        readDate(InputText.strip(deliveryDate)),
        recipient,
        OrderText.normalize(message),
        customer);
  }

  /** 届け日の範囲のほかの、入力の値の誤りを、CT4 の欄の順にすべて返す。1 つの欄には 1 つだけ（BR3.1、BR23.5）。確定のときの確かめ（BR24.1）にも使う。 */
  public List<FieldError> inputErrors() {
    Map<String, String> values = new LinkedHashMap<>();
    values.put("recipient.name", recipient.name());
    values.put("recipient.address", recipient.address());
    values.put("recipient.phone", recipient.phone());
    values.put("message", message);
    values.put("customer.name", customer.name());
    values.put("customer.phone", customer.phone());
    values.put("customer.email", customer.email());
    List<FieldError> errors = new ArrayList<>();
    if (deliveryDate.isEmpty()) {
      errors.add(FieldError.required(DELIVERY_DATE));
    }
    values.forEach((field, value) -> OrderInputRules.check(field, value).ifPresent(errors::add));
    return List.copyOf(errors);
  }

  /** 内容の確認に進むときの誤りを、すべて返す。届け日が範囲の外なら、届け日の誤りとして先頭に置く（BR3.2、BR23.5）。 */
  public List<FieldError> errors(DeliveryPeriod period) {
    List<FieldError> errors = new ArrayList<>();
    if (isOutOf(period)) {
      errors.add(FieldError.outOfRange(DELIVERY_DATE));
    }
    errors.addAll(inputErrors());
    return List.copyOf(errors);
  }

  /** 届け日が入っていて、範囲の外か。 */
  public boolean isOutOf(DeliveryPeriod period) {
    return deliveryDate.filter(date -> !period.contains(date)).isPresent();
  }

  /** 受け付けた受注と、同じ内容か（BR4.2）。 */
  public boolean hasSameContentsAs(Order accepted) {
    return bouquetId.equals(accepted.bouquet().bouquetId())
        && deliveryDate.equals(Optional.of(accepted.deliveryDate()))
        && recipient.equals(accepted.recipient())
        && message.equals(accepted.message())
        && customer.equals(accepted.customer());
  }

  private static Optional<LocalDate> readDate(String text) {
    try {
      return Optional.of(LocalDate.parse(text));
    } catch (DateTimeParseException unreadable) {
      return Optional.empty();
    }
  }

  @Override
  public String toString() {
    return "OrderRequest[***]";
  }
}
