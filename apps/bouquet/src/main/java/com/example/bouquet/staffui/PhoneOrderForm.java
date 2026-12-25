package com.example.bouquet.staffui;

import com.example.bouquet.ordering.application.OrderInput;
import com.example.bouquet.ordering.application.OrderInput.CustomerInput;
import com.example.bouquet.ordering.application.OrderInput.RecipientInput;
import com.example.bouquet.ordering.application.Quote;
import com.example.bouquet.shared.WholeNumber;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;
import org.springframework.util.MultiValueMap;

/**
 * S7 の欄に入っている文字（PhoneOrderInput）。受け付けるまで、画面の欄だけに置き、サーバーに保存しない（SD48）。受注の経路の欄は読まない（SD47）。
 * 個人情報を含むので、文字にしても中身を出さない（BR42.3）。
 *
 * @param submissionKey S7 を開いたときに作った、送り直しを見分ける印
 * @param order 入力。花束の番号を含む
 */
record PhoneOrderForm(String submissionKey, OrderInput order) {

  /** 花束の番号の決まった形。カタログは、いつも UUID の正規の形で作る（BR38.2）。 */
  private static final Pattern BOUQUET_ID =
      Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");

  /** 読めない価格や本数に使う値。登録できる花束にはないので、受け付けのときに「変わった」と分かる。 */
  private static final int UNREADABLE = 0;

  /** まだ何も入力していない注文。 */
  static PhoneOrderForm empty(String submissionKey) {
    return new PhoneOrderForm(
        submissionKey,
        new OrderInput("", "", new RecipientInput("", "", ""), "", new CustomerInput("", "", "")));
  }

  /** 届いた欄から読む。届かなかった欄は、空として扱う。 */
  static PhoneOrderForm read(MultiValueMap<String, String> sent) {
    return new PhoneOrderForm(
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

  /** 確認の画面の見えない欄から、示していた花束の内容を読む。 */
  static Quote quote(MultiValueMap<String, String> sent) {
    List<String> ids = sent.getOrDefault("materialId", List.of());
    List<String> names = sent.getOrDefault("materialName", List.of());
    List<String> quantities = sent.getOrDefault("quantity", List.of());
    List<Quote.Material> materials = new ArrayList<>();
    for (int row = 0; row < ids.size(); row++) {
      materials.add(
          new Quote.Material(ids.get(row), valueAt(names, row), number(valueAt(quantities, row))));
    }
    return new Quote(value(sent, "bouquetName"), number(value(sent, "price")), materials);
  }

  /** 花束が選ばれているか。花束の番号が決まった形のときだけ選ばれているとする（BR38.2）。 */
  boolean hasBouquet() {
    return BOUQUET_ID.matcher(order.bouquetId()).matches();
  }

  /** 花束を選ばれていない状態にした入力。ほかの欄は残す（BR38.2）。 */
  PhoneOrderForm withoutBouquet() {
    return new PhoneOrderForm(
        submissionKey,
        new OrderInput(
            "", order.deliveryDate(), order.recipient(), order.message(), order.customer()));
  }

  /** 届け日を選ばれていない状態にした入力。ほかの欄は残す（BR39.5）。 */
  PhoneOrderForm withoutDeliveryDate() {
    return new PhoneOrderForm(
        submissionKey,
        new OrderInput(
            order.bouquetId(), "", order.recipient(), order.message(), order.customer()));
  }

  static String value(MultiValueMap<String, String> sent, String name) {
    return Objects.requireNonNullElse(sent.getFirst(name), "");
  }

  private static int number(String text) {
    return WholeNumber.parse(text).orElse(UNREADABLE);
  }

  private static String valueAt(List<String> values, int row) {
    return row < values.size() ? values.get(row) : "";
  }

  @Override
  public String toString() {
    return "PhoneOrderForm[***]";
  }
}
