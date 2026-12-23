package com.bouquet.ordering.internal;

import com.bouquet.accounts.parts.Operator;
import com.bouquet.ordering.screen.OrderListRow;
import com.bouquet.ordering.screen.OrderNumber;
import com.bouquet.ordering.screen.OwnOrder;
import com.bouquet.ordering.screen.Recipient;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import java.util.List;

/** 受注の読み取りです。確定とは分けて持ちます（logical-components.md）。 */
final class OrderReads {

  private final CustomerOrderRepository orders;

  OrderReads(CustomerOrderRepository orders) {
    this.orders = orders;
  }

  /** 自分の注文だけを読みます。ない注文と、ほかの得意先の注文は、同じ理由で断ります（BR5.4）。 */
  Result<OwnOrder> ownOrder(Operator customer, OrderNumber orderNumber) {
    return orders
        .findById(orderNumber.value())
        .filter(order -> isOwn(order, customer))
        .map(order -> Result.ok(viewOf(order)))
        .orElseGet(() -> Result.refused(RefusalReason.NOT_FOUND));
  }

  Result<List<OrderListRow>> listRows() {
    return Result.ok(orders.findListRows());
  }

  private static boolean isOwn(CustomerOrder order, Operator customer) {
    return order.customerId() != null && order.customerId() == customer.id();
  }

  private static OwnOrder viewOf(CustomerOrder order) {
    return new OwnOrder(
        new OrderNumber(order.orderNumber()),
        order.bouquetName(),
        order.price(),
        order.deliveryDate(),
        new Recipient(order.recipientName(), order.recipientAddress(), order.recipientPhone()),
        order.message());
  }
}
