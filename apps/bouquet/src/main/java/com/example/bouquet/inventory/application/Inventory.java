package com.example.bouquet.inventory.application;

import com.example.bouquet.inventory.domain.ArrivalPlan;
import com.example.bouquet.inventory.domain.ArrivalPlanEntry;
import com.example.bouquet.inventory.domain.ArrivalPlanRepository;
import com.example.bouquet.inventory.domain.PlannedArrival;
import com.example.bouquet.inventory.domain.Receipt;
import com.example.bouquet.inventory.domain.Stock;
import com.example.bouquet.inventory.domain.StockCount;
import com.example.bouquet.inventory.domain.StockRepository;
import com.example.bouquet.productcatalog.application.ProductCatalog;
import com.example.bouquet.shared.FieldError;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 現在の在庫と入荷予定を、読み、入れ替える（CT7）。 */
@Service
public class Inventory {

  private final StockRepository stocks;
  private final ArrivalPlanRepository plans;
  private final ProductCatalog catalog;

  /** 在庫と入荷予定の保存先と、花材があるかを確かめる相手を受け取る。 */
  public Inventory(StockRepository stocks, ArrivalPlanRepository plans, ProductCatalog catalog) {
    this.stocks = stocks;
    this.plans = plans;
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
    boolean registered = lockMaterial(materialId);
    StockCount count =
        new StockCount(
            lots.stream().map(lot -> new StockCount.Row(lot.arrivedOn(), lot.quantity())).toList(),
            now.toLocalDate());
    List<FieldError> errors = count.errors();
    if (!errors.isEmpty()) {
      return new StockSaveResult.InvalidInput(errors);
    }
    if (!registered) {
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
    boolean registered = lockMaterial(materialId);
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
    if (!registered) {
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

  /**
   * 届いた花材を在庫に移し、予定を消す（BR11）。
   *
   * <p>行は、必ず在庫、入荷予定の順に押さえる。順番が混ざると、互いに待ち合って進めなくなるため（RD9）。
   */
  @Transactional
  public ReceiveArrivalResult receiveArrival(ReceiptInput input, OffsetDateTime now) {
    boolean registered = lockMaterial(input.materialId());
    Receipt receipt = new Receipt(input.arrivedOn(), input.quantity(), input.alreadyCounted());
    List<FieldError> errors = receipt.errors(now.toLocalDate());
    if (!errors.isEmpty()) {
      return new ReceiveArrivalResult.InvalidInput(errors);
    }
    if (!registered) {
      return new ReceiveArrivalResult.MaterialNotFound();
    }
    Optional<Stock> stock = stocks.findForUpdate(input.materialId());
    if (stock.isEmpty()) {
      return new ReceiveArrivalResult.StockNotEntered();
    }
    Optional<ArrivalPlan> plan =
        plans
            .findForUpdate(input.materialId())
            .filter(found -> found.find(input.arrivalId()).isPresent());
    if (plan.isEmpty()) {
      return new ReceiveArrivalResult.ArrivalGone();
    }
    return earlierChange(input, stock.get(), plan.get())
        .orElseGet(() -> move(receipt, stock.get(), plan.get(), input.arrivalId(), now));
  }

  /** ほかの人が先に変えていれば、変わっていたほうの今の内容。 */
  private static Optional<ReceiveArrivalResult> earlierChange(
      ReceiptInput input, Stock stock, ArrivalPlan plan) {
    Optional<StockSaveResult.Conflict> stockChange =
        Optional.of(stock)
            .filter(current -> current.version() != input.expectedStockVersion())
            .map(Inventory::conflictOf);
    Optional<ArrivalPlanSaveResult.Conflict> planChange =
        Optional.of(plan)
            .filter(current -> current.version() != input.expectedPlanVersion())
            .map(current -> new ArrivalPlanSaveResult.Conflict(ArrivalPlanView.of(current)));
    return stockChange.isEmpty() && planChange.isEmpty()
        ? Optional.empty()
        : Optional.of(new ReceiveArrivalResult.Conflict(stockChange, planChange));
  }

  private ReceiveArrivalResult move(
      Receipt receipt, Stock stock, ArrivalPlan plan, String arrivalId, OffsetDateTime now) {
    Receipt.Decision decision = receipt.decide(stock);
    if (decision == Receipt.Decision.ASK) {
      return new ReceiveArrivalResult.CountedAnswerRequired(stock.countedAt());
    }
    Stock nextStock = stock;
    if (decision == Receipt.Decision.ADD) {
      Optional<Stock> added = stock.receive(receipt.lot(), now);
      if (added.isEmpty()) {
        return new ReceiveArrivalResult.InvalidInput(
            List.of(FieldError.notNonNegativeInteger("quantity")));
      }
      nextStock = added.get();
      requireReplaced(stocks.replace(nextStock));
    }
    ArrivalPlan nextPlan = plan.without(arrivalId, now);
    requireReplaced(plans.replace(nextPlan));
    return new ReceiveArrivalResult.Received(StockView.of(nextStock), ArrivalPlanView.of(nextPlan));
  }

  /** 行を押さえているので、断られることはない。断られたら、片方だけが残らないように、ひとまとまりを取り消す。 */
  private static void requireReplaced(boolean replaced) {
    if (!replaced) {
      throw new IllegalStateException("押さえた行が、ほかで変えられました");
    }
  }

  /**
   * 花材の行を押さえてから、花材があるかを確かめる（RD24）。押さえたあとは、花材の削除が終わるのを待ってから進むので、消えた花材の在庫の行を作らない。
   *
   * <p>行は、花材、在庫、入荷予定の順に押さえる（RD9、RD23）。
   */
  private boolean lockMaterial(String materialId) {
    return catalog.lockMaterials(List.of(materialId)).contains(materialId);
  }

  /** 花材の、在庫と入荷予定の残りの本数（CT7）。 */
  public RemainingView getRemaining(String materialId) {
    long stock =
        stocks.find(materialId).stream()
            .flatMap(found -> found.lots().stream())
            .mapToLong(lot -> lot.quantity())
            .sum();
    long arrivals =
        plans.find(materialId).stream()
            .flatMap(found -> found.arrivals().stream())
            .mapToLong(PlannedArrival::quantity)
            .sum();
    return new RemainingView(atMost(stock), atMost(arrivals));
  }

  /**
   * 花材の在庫と入荷予定を消す（BR21.5）。残りの本数があれば、何も消さずにその本数を返す。花材の行を押さえたひとまとまりの中で、削除の部品だけが呼ぶ（RD25）。
   *
   * <p>在庫、入荷予定の順に消す。
   */
  @Transactional
  public RemainingView clearMaterial(String materialId) {
    RemainingView remaining = getRemaining(materialId);
    if (remaining.stockQuantity() > 0 || remaining.arrivalQuantity() > 0) {
      return remaining;
    }
    stocks.remove(materialId);
    plans.remove(materialId);
    return remaining;
  }

  private static int atMost(long quantity) {
    return (int) Math.min(quantity, Integer.MAX_VALUE);
  }

  /** 先の変更を知らせるときに示す、今の在庫と、最後に変えた日時。内容、版の番号、日時を 1 回で読む（RD12）。 */
  public StockSaveResult.Conflict describeConflict(String materialId) {
    return stocks
        .find(materialId)
        .map(Inventory::conflictOf)
        .orElseGet(() -> new StockSaveResult.Conflict(Optional.empty(), Optional.empty()));
  }

  private static StockSaveResult.Conflict conflictOf(Stock current) {
    return new StockSaveResult.Conflict(
        Optional.of(StockView.of(current)), Optional.of(current.changedAt()));
  }
}
