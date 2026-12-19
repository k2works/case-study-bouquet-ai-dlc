package com.example.bouquet.inventory.application;

import com.example.bouquet.inventory.domain.ArrivalPlan;
import com.example.bouquet.inventory.domain.ArrivalPlanEntry;
import com.example.bouquet.inventory.domain.ArrivalPlanRepository;
import com.example.bouquet.inventory.domain.PlannedArrival;
import com.example.bouquet.inventory.domain.Stock;
import com.example.bouquet.inventory.domain.StockCount;
import com.example.bouquet.inventory.domain.StockRepository;
import com.example.bouquet.productcatalog.application.ProductCatalog;
import com.example.bouquet.shared.FieldError;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 現在の在庫と入荷予定を、読み、入れ替える（CT7）。 */
@Service
public class Inventory {

  private final StockRepository stocks;
  private final ArrivalPlanRepository plans;
  private final ProductCatalog catalog;

  /** 在庫と入荷予定の保存先と、花材があるかを確かめる相手を受け取る。 */
  @Autowired
  public Inventory(StockRepository stocks, ArrivalPlanRepository plans, ProductCatalog catalog) {
    this.stocks = stocks;
    this.plans = plans;
    this.catalog = catalog;
  }

  /** 在庫だけを扱うときの組み立て。入荷予定の操作は使えない。 */
  public Inventory(StockRepository stocks, ProductCatalog catalog) {
    this(stocks, null, catalog);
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
      return describeConflict(materialId);
    }
    return new StockSaveResult.Saved(StockView.of(next));
  }

  /** 花材の今の入荷予定を返す。まだ保存がなければ、行がなく、版の番号が 0 のもの。 */
  public ArrivalPlanView getArrivalPlan(String materialId) {
    return plans
        .find(materialId)
        .map(ArrivalPlanView::of)
        .orElseGet(() -> ArrivalPlanView.empty(materialId));
  }

  /** 保存してあるすべての入荷予定を返す。 */
  public List<ArrivalPlanView> listArrivalPlans() {
    return plans.findAll().stream().map(ArrivalPlanView::of).toList();
  }

  /** 入荷予定を入れ替える（BR10.3）。expectedVersion は、画面を開いたときの版の番号。まだ保存がなければ 0。 */
  @Transactional
  public ArrivalPlanSaveResult replaceArrivalPlan(
      String materialId, List<ArrivalInput> rows, int expectedVersion, OffsetDateTime now) {
    ArrivalPlan current =
        plans
            .findForUpdate(materialId)
            .orElseGet(() -> new ArrivalPlan(materialId, List.of(), now, 0));
    boolean unchanged = current.version() == expectedVersion;
    ArrivalPlanEntry entry =
        new ArrivalPlanEntry(
            rows.stream()
                .map(row ->
                    new ArrivalPlanEntry.Row(row.arrivalId(), row.expectedOn(), row.quantity()))
                .toList(),
            now.toLocalDate());
    List<FieldError> errors = entry.errors(Optional.of(current).filter(_ -> unchanged));
    if (!errors.isEmpty()) {
      return new ArrivalPlanSaveResult.InvalidInput(errors);
    }
    if (!isRegistered(materialId)) {
      return new ArrivalPlanSaveResult.MaterialNotFound();
    }
    // 番号は、ほかの行の番号から当てられないように、乱数で作る
    List<PlannedArrival> arrivals = entry.arrivals(() -> UUID.randomUUID().toString());
    if (!unchanged
        || !plans.replace(new ArrivalPlan(materialId, arrivals, now, expectedVersion + 1))) {
      return new ArrivalPlanSaveResult.Conflict(getArrivalPlan(materialId));
    }
    return new ArrivalPlanSaveResult.Saved(getArrivalPlan(materialId));
  }

  private boolean isRegistered(String materialId) {
    return catalog.listMaterials().stream()
        .anyMatch(material -> material.materialId().equals(materialId));
  }

  /** 先の変更を知らせるときに示す、今の在庫と、最後に変えた日時。内容、版の番号、日時を 1 回で読む（RD12）。 */
  public StockSaveResult.Conflict describeConflict(String materialId) {
    Optional<Stock> current = stocks.find(materialId);
    return new StockSaveResult.Conflict(current.map(StockView::of), current.map(Stock::changedAt));
  }
}
