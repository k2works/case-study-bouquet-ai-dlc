package bouquet.ordering;

import bouquet.catalog.Catalog;
import bouquet.operationlog.NewEntry;
import bouquet.operationlog.OperationLog;
import bouquet.ordering.calculation.BundlingRules;
import bouquet.ordering.calculation.OrderStates;
import bouquet.shared.Actor;
import bouquet.shared.BusinessCalendar;
import bouquet.shared.Conflict;
import bouquet.shared.Refusal;
import bouquet.shared.Result;
import bouquet.shared.database.Transactions;
import bouquet.stockplanning.StockPlanning;
import java.time.Duration;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 出荷できずの取引（BR42.1、BR42.2）。共通の門（{@code runChangingStock}）の中で、単品を押さえ、受注を押さえて、出荷できずにし、使用予定を外す。
 * 結束の列は通らない。在庫の本数は変えない。材料が足りているかは確かめない。
 */
@Service
class CouldNotShipping {
  private static final Logger LOG = LoggerFactory.getLogger(CouldNotShipping.class);

  static final String KIND = "order.could-not-ship";

  private final OrderStore orders;
  private final Catalog catalog;
  private final StockPlanning planning;
  private final OperationLog operationLog;
  private final Transactions transactions;
  private final BusinessCalendar calendar;

  CouldNotShipping(
      OrderStore orders,
      Catalog catalog,
      StockPlanning planning,
      OperationLog operationLog,
      Transactions transactions,
      BusinessCalendar calendar) {
    this.orders = orders;
    this.catalog = catalog;
    this.planning = planning;
    this.operationLog = operationLog;
    this.transactions = transactions;
    this.calendar = calendar;
  }

  Result<Order> markCouldNotShip(Actor actor, String orderNumber, int version) {
    var started = System.nanoTime();
    Result<Order> result;
    try {
      result =
          transactions.runChangingStock(actor, () -> inCouldNotShip(actor, orderNumber, version));
    } catch (RuntimeException e) {
      return failed(e, started);
    }
    var millis = Duration.ofNanos(System.nanoTime() - started).toMillis();
    if (result.isDone()) {
      LOG.atInfo()
          .addKeyValue("event", "order.could-not-ship-completed")
          .addKeyValue("orderNumber", orderNumber)
          .addKeyValue("staffId", actor.id())
          .addKeyValue("millis", millis)
          .log("出荷できずにしました。");
    } else {
      LOG.atInfo()
          .addKeyValue("event", "order.bundle-rejected")
          .addKeyValue("operation", "could-not-ship")
          .addKeyValue("reason", result.refusal().reason())
          .addKeyValue("staffId", actor.id())
          .addKeyValue("millis", millis)
          .log("出荷できずを断りました。");
    }
    return result;
  }

  private Result<Order> inCouldNotShip(Actor actor, String orderNumber, int version) {
    var first = orders.find(orderNumber);
    if (first.isEmpty()) {
      return Result.refused(Refusal.NOT_FOUND);
    }
    // ① 単品を、コードの順に先に押さえる。
    var codes =
        first.get().materials().stream()
            .map(OrderMaterial::itemCode)
            .collect(Collectors.toCollection(TreeSet::new));
    catalog.lockItems(codes);
    // ② 受注を押さえて、版、状態、日付を確かめる。
    var found = orders.lock(orderNumber);
    if (found.isEmpty()) {
      return Result.refused(Refusal.NOT_FOUND);
    }
    var order = found.get();
    if (order.version() != version) {
      return Result.refused(Refusal.CHANGED_BY_OTHER, new Conflict(null, null, order));
    }
    var today = calendar.today();
    var reason =
        BundlingRules.refusalOf(
            BundlingRules.couldNotShipOutcome(order.status(), today, order.shipDate()));
    if (reason != null) {
      return Result.refused(reason, order.status());
    }
    // ③ 使用予定を外し、状態を変え、操作の記録を足す。
    planning.removePlannedUses(orderNumber);
    if (!orders.updateStatus(orderNumber, version, OrderStates.COULD_NOT_SHIP, null, today)) {
      return Result.refused(Refusal.CHANGED_BY_OTHER, new Conflict(null, null, order));
    }
    operationLog.appendEntry(
        actor,
        new NewEntry(
            KIND, "order", orderNumber, orderNumber, order.customerId(), "出荷できずにした", null));
    return Result.done(orders.find(orderNumber).orElseThrow());
  }

  private static Result<Order> failed(RuntimeException e, long started) {
    var cause = BusyFailures.causeOf(e);
    if (cause != null) {
      LOG.atInfo()
          .addKeyValue("event", "order.bundle-rejected")
          .addKeyValue("operation", "could-not-ship")
          .addKeyValue("reason", BusyFailures.LOCK_TIMEOUT)
          .addKeyValue("cause", cause)
          .addKeyValue("waitedMillis", Duration.ofNanos(System.nanoTime() - started).toMillis())
          .log("出荷できずを待ちきれず、断りました。");
      return Result.refused(BusyFailures.LOCK_TIMEOUT, cause);
    }
    LOG.atError()
        .addKeyValue("event", "order.could-not-ship-failed")
        .addKeyValue("exception", e.getClass().getName())
        .setCause(e)
        .log("出荷できずの途中で失敗し、全部を取り消しました。");
    throw e;
  }
}
