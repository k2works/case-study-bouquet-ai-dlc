package com.example.bouquet.storefrontui;

import com.example.bouquet.ordering.application.OrderInput;
import com.example.bouquet.ordering.application.OrderInput.CustomerInput;
import com.example.bouquet.ordering.application.OrderInput.RecipientInput;
import java.util.Objects;
import org.springframework.util.MultiValueMap;

/**
 * 注文の欄に入っている文字。確定するまで、画面の欄だけに置く。個人情報を含むので、文字にしても中身を出さない（BR9.1）。
 *
 * @param submissionKey C2 を開いたときに作った、送り直しを見分ける印
 * @param order 入力
 */
record OrderForm(String submissionKey, OrderInput order) {

  /** まだ何も入力していない注文。 */
  static OrderForm empty(String submissionKey, String bouquetId) {
    return new OrderForm(
        submissionKey,
        new OrderInput(
            bouquetId, "", new RecipientInput("", "", ""), "", new CustomerInput("", "", "")));
  }

  /** 届いた欄から読む。届かなかった欄は、空として扱う。 */
  static OrderForm read(MultiValueMap<String, String> sent) {
    return new OrderForm(
        value(sent, "submissionKey"),
        new OrderInput(
            value(sent, "bouquetId"),
            value(sent, "deliveryDate"),
            new RecipientInput(
                value(sent, "recipientName"),
                value(sent, "recipientAddress"),
                value(sent, "recipientPhone")),
            value(sent, "message"),
            new CustomerInput(
                value(sent, "customerName"),
                value(sent, "customerPhone"),
                value(sent, "customerEmail"))));
  }

  /** 届け日を選ばれていない状態にした入力。ほかの欄は残す（BR24.5）。 */
  OrderForm withoutDeliveryDate() {
    return new OrderForm(
        submissionKey,
        new OrderInput(
            order.bouquetId(), "", order.recipient(), order.message(), order.customer()));
  }

  static String value(MultiValueMap<String, String> sent, String name) {
    return Objects.requireNonNullElse(sent.getFirst(name), "");
  }

  @Override
  public String toString() {
    return "OrderForm[***]";
  }
}
