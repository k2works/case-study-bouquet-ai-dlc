package bouquet.customerweb;

import bouquet.ordering.Order;
import bouquet.ordering.calculation.OrderStates;
import bouquet.shared.JapaneseText;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** 画面に示す受注。状態は、色だけでなく、記号と文字で示す（NFR11.10）。 */
public record OrderView(
    String orderNumber,
    String productName,
    String price,
    String deliveryDate,
    String shipDate,
    String statusLabel,
    String statusMark,
    String status,
    @Nullable String recipientName,
    @Nullable String recipientAddress,
    @Nullable String recipientPhone,
    @Nullable String senderName,
    @Nullable String message,
    boolean isAnonymized) {

  private static final Map<String, String> MARKS =
      Map.of(
          OrderStates.ACCEPTED, "●",
          OrderStates.BUNDLED, "◆",
          OrderStates.SHIPPED, "✔",
          OrderStates.COULD_NOT_SHIP, "▲",
          OrderStates.CANCELLED, "✕");

  static OrderView of(Order order) {
    return new OrderView(
        order.orderNumber(),
        order.productName(),
        JapaneseText.money(order.price()),
        JapaneseText.date(order.deliveryDate()),
        JapaneseText.date(order.shipDate()),
        OrderStates.labelOf(order.status()),
        MARKS.getOrDefault(order.status(), "・"),
        order.status(),
        order.recipientName(),
        order.recipientAddress(),
        order.recipientPhone(),
        order.senderName(),
        order.message(),
        order.anonymizedAt() != null);
  }
}
