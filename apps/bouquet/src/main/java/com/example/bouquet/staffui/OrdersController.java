package com.example.bouquet.staffui;

import com.example.bouquet.ordering.application.OrderList;
import com.example.bouquet.ordering.application.OrderScope;
import com.example.bouquet.ordering.application.OrderSummary;
import com.example.bouquet.ordering.application.Ordering;
import java.time.OffsetDateTime;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.servlet.ModelAndView;

/** S2 受注一覧（W7）。ログインしたあとに最初に開く。 */
@Controller
class OrdersController {

  private final Ordering ordering;

  OrdersController(Ordering ordering) {
    this.ordering = ordering;
  }

  @GetMapping(StaffAddresses.ORDERS)
  ModelAndView listOrders(@RequestAttribute(StaffScreenAdvice.NOW) OffsetDateTime now) {
    OrderList found = ordering.listOrders(OrderScope.UPCOMING, now);
    return new ModelAndView("staffui/orders")
        .addObject("orders", found.orders().stream().map(Row::of).toList())
        .addObject("totalCount", found.totalCount());
  }

  /** 表の 1 行。届け先の名前を含むので、文字にしたときは受注番号だけを出す（BR9.1）。 */
  record Row(
      String orderNumber,
      String orderedAt,
      String bouquetName,
      String shippingDate,
      String deliveryDate,
      String recipientName) {

    private static Row of(OrderSummary order) {
      return new Row(
          order.orderNumber(),
          DateTexts.time(order.orderedAt()),
          order.bouquetName(),
          DateTexts.dateWithDay(order.shippingDate()),
          DateTexts.dateWithDay(order.deliveryDate()),
          order.recipientName());
    }

    @Override
    public String toString() {
      return "Row[" + orderNumber + "]";
    }
  }
}
