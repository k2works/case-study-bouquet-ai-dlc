package com.bouquet.ordering.internal;

import com.bouquet.accounts.parts.Operator;
import com.bouquet.ordering.screen.OrderDetail;
import com.bouquet.ordering.screen.OrderNumber;
import com.bouquet.ordering.screen.OrderStatus;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * 受注の取り消しです（BR21.1〜BR21.3）。
 *
 * <p>取り消しは 1 つの更新で決めます。更新が 0 行のときだけ、読み直して断る理由を決めます。先に読んでから書くことはしません。
 */
final class OrderCancellation {

  private final OrderWrites writes;
  private final OrderReads reads;

  OrderCancellation(OrderWrites writes, OrderReads reads) {
    this.writes = writes;
    this.reads = reads;
  }

  Result<OrderDetail> cancel(Operator clerk, OrderNumber orderNumber, OffsetDateTime now) {
    LocalDate today = now.toLocalDate();
    int changed = writes.cancel(orderNumber.value(), now, clerk.id(), clerk.name(), today);
    return changed == 1 ? reads.detail(orderNumber, today) : refusalFor(orderNumber, today);
  }

  /** 0 行だったときの理由です。すでに取消かどうかを先に見ます（BR21.1）。 */
  private Result<OrderDetail> refusalFor(OrderNumber orderNumber, LocalDate today) {
    return writes
        .stateOf(orderNumber.value())
        .map(state -> {
          if (state.status() == OrderStatus.CANCELLED) {
            return Result.<OrderDetail>refused(RefusalReason.ALREADY_UPDATED);
          }
          return state.shippingDate().isAfter(today)
              ? Result.<OrderDetail>failed()
              : Result.<OrderDetail>refused(RefusalReason.CANCEL_TOO_LATE);
        })
        .orElseGet(() -> Result.refused(RefusalReason.NOT_FOUND));
  }
}
