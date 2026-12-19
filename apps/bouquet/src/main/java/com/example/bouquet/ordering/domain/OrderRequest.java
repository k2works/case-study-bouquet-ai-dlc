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

  /** 空になっている必須の欄を、画面の順にすべて返す（BR3.1）。 */
  public List<FieldError> missingFields() {
    Map<String, Boolean> missing = new LinkedHashMap<>();
    missing.put(DELIVERY_DATE, deliveryDate.isEmpty());
    missing.put("recipient.name", recipient.name().isEmpty());
    missing.put("recipient.address", recipient.address().isEmpty());
    missing.put("recipient.phone", recipient.phone().isEmpty());
    missing.put("customer.name", customer.name().isEmpty());
    missing.put("customer.phone", customer.phone().isEmpty());
    return missing.entrySet().stream()
        .filter(Map.Entry::getValue)
        .map(field -> FieldError.required(field.getKey()))
        .toList();
  }

  /** 内容の確認に進むときの誤りを、すべて返す（BR3.1、BR3.2）。 */
  public List<FieldError> errors(DeliveryPeriod period) {
    List<FieldError> errors = new ArrayList<>();
    if (isOutOf(period)) {
      errors.add(FieldError.outOfRange(DELIVERY_DATE));
    }
    errors.addAll(missingFields());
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
