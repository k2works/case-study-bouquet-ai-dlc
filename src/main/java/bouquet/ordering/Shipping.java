package bouquet.ordering;

import bouquet.operationlog.NewEntry;
import bouquet.operationlog.OperationLog;
import bouquet.ordering.calculation.OrderStates;
import bouquet.shared.Actor;
import bouquet.shared.BusinessCalendar;
import bouquet.shared.Conflict;
import bouquet.shared.Refusal;
import bouquet.shared.Result;
import bouquet.shared.database.Transactions;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 出荷の取引（BR41.1）。社内の読み取りの門（{@link StaffReadGate}。2 席、待ち 3 秒）を通り、選んだ受注を注文番号の順に押さえて、出荷済みにする。
 *
 * <p>在庫と使用予定は変えないので、共通の門も単品の押さえも使わない。1 件でも断れば、全部が元のまま。
 */
@Service
class Shipping {
  private static final Logger LOG = LoggerFactory.getLogger(Shipping.class);

  static final String KIND = "order.shipped";

  private final OrderStore orders;
  private final OperationLog operationLog;
  private final Transactions transactions;
  private final BusinessCalendar calendar;
  private final StaffReadGate gate;

  Shipping(
      OrderStore orders,
      OperationLog operationLog,
      Transactions transactions,
      BusinessCalendar calendar,
      StaffReadGate gate) {
    this.orders = orders;
    this.operationLog = operationLog;
    this.transactions = transactions;
    this.calendar = calendar;
    this.gate = gate;
  }

  Result<List<Order>> ship(Actor actor, List<BundlingTarget> targets) {
    var checked =
        bouquet.ordering.calculation.BundlingRules.checkShipTargets(
            targets.stream().map(BundlingTarget::orderNumber).toList());
    if (checked != null) {
      return Result.refused(Refusal.INVALID_INPUT, checked);
    }
    var started = System.nanoTime();
    Result<List<Order>> result;
    try {
      var sorted =
          targets.stream().sorted(Comparator.comparing(BundlingTarget::orderNumber)).toList();
      result = gate.run(() -> transactions.runInOneTransaction(actor, () -> inShip(actor, sorted)));
    } catch (RuntimeException e) {
      return failed(e, started);
    }
    var millis = Duration.ofNanos(System.nanoTime() - started).toMillis();
    if (result.isDone()) {
      LOG.atInfo()
          .addKeyValue("event", "order.ship-completed")
          .addKeyValue("orderCount", result.value().size())
          .addKeyValue("staffId", actor.id())
          .addKeyValue("millis", millis)
          .log("出荷済みにしました。");
    } else {
      LOG.atInfo()
          .addKeyValue("event", "order.bundle-rejected")
          .addKeyValue("operation", "ship")
          .addKeyValue("reason", result.refusal().reason())
          .addKeyValue("staffId", actor.id())
          .addKeyValue("millis", millis)
          .log("出荷を断りました。");
    }
    return result;
  }

  private Result<List<Order>> inShip(Actor actor, List<BundlingTarget> sorted) {
    var today = calendar.today();
    var locked = new ArrayList<Order>();
    for (var target : sorted) {
      var found = orders.lock(target.orderNumber());
      if (found.isEmpty()) {
        return Result.refused(Refusal.NOT_FOUND, target.orderNumber());
      }
      var order = found.get();
      if (order.version() != target.version()) {
        return Result.refused(Refusal.CHANGED_BY_OTHER, new Conflict(null, null, order));
      }
      if (!order.status().equals(OrderStates.BUNDLED)) {
        return Result.refused(Ordering.TRANSITION_NOT_ALLOWED, order.status());
      }
      locked.add(order);
    }
    for (var order : locked) {
      if (!orders.updateStatus(
          order.orderNumber(), order.version(), OrderStates.SHIPPED, today, null)) {
        return Result.refused(Refusal.CHANGED_BY_OTHER, new Conflict(null, null, order));
      }
      operationLog.appendEntry(
          actor,
          new NewEntry(
              KIND,
              "order",
              order.orderNumber(),
              order.orderNumber(),
              order.customerId(),
              "出荷済みにした",
              null));
    }
    return Result.done(
        locked.stream().map(order -> orders.find(order.orderNumber()).orElseThrow()).toList());
  }

  private static Result<List<Order>> failed(RuntimeException e, long started) {
    var cause = BusyFailures.causeOf(e);
    if (cause != null) {
      LOG.atInfo()
          .addKeyValue("event", "order.bundle-rejected")
          .addKeyValue("operation", "ship")
          .addKeyValue("reason", BusyFailures.LOCK_TIMEOUT)
          .addKeyValue("cause", cause)
          .addKeyValue("waitedMillis", Duration.ofNanos(System.nanoTime() - started).toMillis())
          .log("出荷を待ちきれず、断りました。");
      return Result.refused(BusyFailures.LOCK_TIMEOUT, cause);
    }
    LOG.atError()
        .addKeyValue("event", "order.ship-failed")
        .addKeyValue("exception", e.getClass().getName())
        .setCause(e)
        .log("出荷の途中で失敗し、全部を取り消しました。");
    throw e;
  }
}
