package com.bouquet.ordering.internal;

import com.bouquet.ordering.parts.OrderingParts;
import com.bouquet.ordering.parts.OutboundDay;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;

/** 契約 C5 の出庫予定です（BR22.1）。 */
@Service
class OrderingPartsService implements OrderingParts {

  private final OrderQueries queries;

  OrderingPartsService(OrderQueries queries) {
    this.queries = queries;
  }

  @Override
  public List<OutboundDay> outbound(long itemId, LocalDate from, LocalDate to) {
    return queries.outbound(itemId, from, to);
  }
}
