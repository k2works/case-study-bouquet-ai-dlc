package com.example.bouquet.storefrontui;

import com.example.bouquet.ordering.application.Quote;
import com.example.bouquet.shared.WholeNumber;
import java.util.ArrayList;
import java.util.List;
import org.springframework.util.MultiValueMap;

/** C3 の見えない欄から、示していた花束の内容を読む。 */
final class SentQuote {

  /** 読めない価格や本数に使う値。登録できる花束にはないので、確定のときに「変わった」と分かる。 */
  private static final int UNREADABLE = 0;

  private SentQuote() {}

  static Quote read(MultiValueMap<String, String> sent) {
    List<String> ids = sent.getOrDefault("materialId", List.of());
    List<String> names = sent.getOrDefault("materialName", List.of());
    List<String> quantities = sent.getOrDefault("quantity", List.of());
    List<Quote.Material> materials = new ArrayList<>();
    for (int row = 0; row < ids.size(); row++) {
      materials.add(
          new Quote.Material(ids.get(row), valueAt(names, row), number(valueAt(quantities, row))));
    }
    return new Quote(
        OrderForm.value(sent, "bouquetName"), number(OrderForm.value(sent, "price")), materials);
  }

  private static int number(String text) {
    return WholeNumber.parse(text).orElse(UNREADABLE);
  }

  private static String valueAt(List<String> values, int row) {
    return row < values.size() ? values.get(row) : "";
  }
}
