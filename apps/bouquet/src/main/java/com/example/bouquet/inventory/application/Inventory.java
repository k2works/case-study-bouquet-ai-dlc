package com.example.bouquet.inventory.application;

import com.example.bouquet.inventory.domain.Stock;
import com.example.bouquet.inventory.domain.StockCount;
import com.example.bouquet.inventory.domain.StockRepository;
import com.example.bouquet.productcatalog.application.ProductCatalog;
import com.example.bouquet.shared.FieldError;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 現在の在庫を読み、入れ替える（CT7）。 */
@Service
public class Inventory {

  private final StockRepository stocks;
  private final ProductCatalog catalog;

  /** 在庫の保存先と、花材があるかを確かめる相手を受け取る。 */
  public Inventory(StockRepository stocks, ProductCatalog catalog) {
    this.stocks = stocks;
    this.catalog = catalog;
  }

  /** 花材の今の在庫を返す。一度も入力していなければ空（BR6.4）。 */
  public Optional<StockView> getStock(String materialId) {
    return stocks.find(materialId).map(StockView::of);
  }

  /** すべての花材の今の在庫を返す。未入力の花材は入れない。 */
  public List<StockView> listStocks() {
    return stocks.findAll().stream().map(StockView::of).toList();
  }

  /** 現在の在庫を入れ替える（BR6.1）。expectedVersion は、画面を開いたときの版の番号。未入力なら 0。 */
  @Transactional
  public StockSaveResult replaceStock(
      String materialId, List<LotInput> lots, int expectedVersion, OffsetDateTime now) {
    StockCount count =
        new StockCount(
            lots.stream().map(lot -> new StockCount.Row(lot.arrivedOn(), lot.quantity())).toList(),
            now.toLocalDate());
    List<FieldError> errors = count.errors();
    if (!errors.isEmpty()) {
      return new StockSaveResult.InvalidInput(errors);
    }
    if (!isRegistered(materialId)) {
      return new StockSaveResult.MaterialNotFound();
    }
    Stock next = new Stock(materialId, count.lots(), now, now, expectedVersion + 1);
    if (!stocks.replace(next)) {
      return conflict(materialId);
    }
    return new StockSaveResult.Saved(StockView.of(next));
  }

  private boolean isRegistered(String materialId) {
    return catalog.listMaterials().stream()
        .anyMatch(material -> material.materialId().equals(materialId));
  }

  private StockSaveResult conflict(String materialId) {
    Optional<Stock> current = stocks.find(materialId);
    return new StockSaveResult.Conflict(current.map(StockView::of), current.map(Stock::changedAt));
  }
}
