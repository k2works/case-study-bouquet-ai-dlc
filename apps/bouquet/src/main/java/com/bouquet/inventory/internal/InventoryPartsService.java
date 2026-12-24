package com.bouquet.inventory.internal;

import com.bouquet.inventory.parts.ArrivalQuantity;
import com.bouquet.inventory.parts.InventoryParts;
import com.bouquet.inventory.parts.LotQuantity;
import com.bouquet.inventory.parts.StockReading;
import java.time.LocalDate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/** 数えた在庫と入荷予定を、同じ時点の内容で読みます（契約 C6、NFR8.47）。 */
@Service
class InventoryPartsService implements InventoryParts {

  private final StockQueries queries;
  private final TransactionTemplate snapshot;

  InventoryPartsService(StockQueries queries, PlatformTransactionManager transactions) {
    this.queries = queries;
    this.snapshot = new TransactionTemplate(transactions);
    this.snapshot.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
    this.snapshot.setReadOnly(true);
    // 呼ぶ側が取引の中にいても、読み取り専用と repeatable read を無視させない（NFR8.47、NFR8.53）
    this.snapshot.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
  }

  @Override
  public StockReading stockAndArrivals(long itemId, LocalDate to) {
    return snapshot.execute(status ->
        queries
            .stock(itemId)
            .map(stock ->
                new StockReading(
                    stock.countedOn(),
                    queries.lots(itemId).stream()
                        .map(lot -> new LotQuantity(lot.arrivedOn(), lot.quantity()))
                        .toList(),
                    queries.arrivalsFrom(itemId, stock.countedOn()).stream()
                        .filter(arrival -> !arrival.arrivesOn().isAfter(to))
                        .map(
                            arrival -> new ArrivalQuantity(arrival.arrivesOn(), arrival.quantity()))
                        .toList()))
            .orElseGet(StockReading::notCounted));
  }
}
