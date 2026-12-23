package com.bouquet.ordering.internal;

import com.bouquet.accounts.parts.Operator;
import com.bouquet.ordering.screen.OrderDetail;
import com.bouquet.ordering.screen.OrderNumber;
import com.bouquet.ordering.screen.OwnOrder;
import com.bouquet.shared.OperatorKind;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import java.time.LocalDate;

/** 受注の読み取りです。確定とは分けて持ちます（logical-components.md）。 */
final class OrderReads {

  private final OrderQueries queries;

  OrderReads(OrderQueries queries) {
    this.queries = queries;
  }

  /** 自分の注文だけを読みます。ない注文と、ほかの得意先の注文は、同じ理由で断ります（BR23.2）。 */
  Result<OwnOrder> ownOrder(Operator customer, OrderNumber orderNumber) {
    return queries
        .own(orderNumber.value())
        .filter(row -> isOwn(row.customerId(), row.channel(), customer))
        .map(row -> Result.ok(row.view()))
        .orElseGet(() -> Result.refused(RefusalReason.NOT_FOUND));
  }

  /** 受注スタッフが読む詳細です。今日の日付で、取り消せるかを決めます（BR21.1）。 */
  Result<OrderDetail> detail(OrderNumber orderNumber, LocalDate today) {
    return queries
        .detail(orderNumber.value())
        .map(found -> Result.ok(found.judgedOn(today)))
        .orElseGet(() -> Result.refused(RefusalReason.NOT_FOUND));
  }

  /** WEB の受注は、受注の得意先が操作者と同じなら、本人の注文です（BR18.2）。 */
  static boolean isOwn(Long ownerId, OrderChannel channel, Operator customer) {
    return channel == OrderChannel.WEB
        && customer.kind() == OperatorKind.CUSTOMER
        && ownerId != null
        && ownerId == customer.id();
  }
}
