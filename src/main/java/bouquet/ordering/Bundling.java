package bouquet.ordering;

import bouquet.catalog.Catalog;
import bouquet.catalog.LockedItem;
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
import bouquet.stockplanning.calculation.ItemNeed;
import bouquet.stockplanning.calculation.OrderNeed;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 結束の取引（BR40.2 から BR40.5）。結束の列（1 席、待ち 5 秒）を通ってから、共通の門（{@code runChangingStock}）の中で、次の順に押さえる。
 * 確定の門（{@code OrderGate}）は使わない。
 *
 * <ol>
 *   <li>出荷日が今日の受付済みの全受注の単品を、コードの順に押さえる
 *   <li>選んだ受注を、注文番号の順に押さえ、版、状態、出荷日を確かめる
 *   <li>全受注と入荷分を読み直し、注文番号の順に割り当て直す。選んだ受注が足りなければ、全部を断る
 *   <li>選んだ受注ごとに、注文番号の順で、入荷分を減らし、使用予定を外し、状態を変え、操作の記録を足す
 * </ol>
 */
@Service
class Bundling {
  private static final Logger LOG = LoggerFactory.getLogger(Bundling.class);

  static final String KIND = "order.bundled";
  static final String INCREASED = "受付済みの受注が増えました。指示を読み直して、もう一度お試しください。";

  private final OrderStore orders;
  private final Catalog catalog;
  private final StockPlanning planning;
  private final OperationLog operationLog;
  private final Transactions transactions;
  private final BusinessCalendar calendar;
  private final BundlingLane lane;

  Bundling(
      OrderStore orders,
      Catalog catalog,
      StockPlanning planning,
      OperationLog operationLog,
      Transactions transactions,
      BusinessCalendar calendar,
      BundlingLane lane) {
    this.orders = orders;
    this.catalog = catalog;
    this.planning = planning;
    this.operationLog = operationLog;
    this.transactions = transactions;
    this.calendar = calendar;
    this.lane = lane;
  }

  /** 選んだ受注を結束済みにする。成功したら、結束済みになった受注を、注文番号の順に返す。 */
  Result<List<Order>> bundle(Actor actor, List<BundlingTarget> targets) {
    var checked =
        BundlingRules.checkTargets(targets.stream().map(BundlingTarget::orderNumber).toList());
    if (checked != null) {
      return Result.refused(Refusal.INVALID_INPUT, checked);
    }
    var started = System.nanoTime();
    var timing = new long[3];
    var counts = new int[2];
    Result<List<Order>> result;
    try {
      var sorted =
          targets.stream().sorted(Comparator.comparing(BundlingTarget::orderNumber)).toList();
      var before = orders.listByShipDate(OrderStates.ACCEPTED, calendar.today());
      var itemCodes = itemsOf(before);
      var seen = before.stream().map(Order::orderNumber).collect(Collectors.toSet());
      result =
          lane.run(() -> {
            timing[2] = System.nanoTime();
            return transactions.runChangingStock(
                actor, () -> timed(timing, () -> inBundle(actor, sorted, itemCodes, seen, counts)));
          });
    } catch (RuntimeException e) {
      return failed(e, started);
    }
    var millis = Duration.ofNanos(System.nanoTime() - started).toMillis();
    if (result.isDone()) {
      LOG.atInfo()
          .addKeyValue("event", "order.bundle-completed")
          .addKeyValue("orderCount", result.value().size())
          .addKeyValue("allocatedOrderCount", counts[1])
          .addKeyValue("lockedItemCount", counts[0])
          .addKeyValue("staffId", actor.id())
          .addKeyValue("laneWaitMillis", Duration.ofNanos(timing[2] - started).toMillis())
          .addKeyValue("waitMillis", Duration.ofNanos(timing[0] - timing[2]).toMillis())
          .addKeyValue("txMillis", Duration.ofNanos(timing[1]).toMillis())
          .addKeyValue("millis", millis)
          .log("結束しました。");
    } else {
      LOG.atInfo()
          .addKeyValue("event", "order.bundle-rejected")
          .addKeyValue("operation", "bundle")
          .addKeyValue("reason", result.refusal().reason())
          .addKeyValue("staffId", actor.id())
          .addKeyValue("millis", millis)
          .log("結束を断りました。");
    }
    return result;
  }

  private static <T> T timed(long[] timing, java.util.function.Supplier<T> work) {
    timing[0] = System.nanoTime();
    try {
      return work.get();
    } finally {
      timing[1] = System.nanoTime() - timing[0];
    }
  }

  /**
   * 取引の前に読んだ受注（出荷日が今日の受付済みの全部。1 回の読み取り）の単品を、コードの順に集める。選んだ受注を 1 件ずつ 読み直さない（最大 50
   * 回の読み取りが接続の予算に入らないため）。選んだ受注がこの中にないときは、取引の中で 状態か日付で断るか、受付済みが増えたとして戻すので、その受注の単品は押さえなくてよい。
   */
  private static Set<String> itemsOf(List<Order> today) {
    var codes = new TreeSet<String>();
    today.forEach(order -> order.materials().forEach(m -> codes.add(m.itemCode())));
    return codes;
  }

  private Result<List<Order>> inBundle(
      Actor actor,
      List<BundlingTarget> sorted,
      Set<String> itemCodes,
      Set<String> seen,
      int[] counts) {
    // ① 単品を、コードの順に先に押さえる。
    var locked =
        catalog.lockItems(itemCodes).stream()
            .map(LockedItem::itemCode)
            .collect(Collectors.toCollection(TreeSet::new));
    counts[0] = locked.size();
    // ② 選んだ受注を、注文番号の順に押さえ、版、状態、出荷日を確かめる。
    var today = calendar.today();
    var selected = new ArrayList<Order>();
    for (var target : sorted) {
      var found = orders.lock(target.orderNumber());
      if (found.isEmpty()) {
        return Result.refused(Refusal.NOT_FOUND, target.orderNumber());
      }
      var order = found.get();
      if (order.version() != target.version()) {
        return Result.refused(Refusal.CHANGED_BY_OTHER, new Conflict(null, null, order));
      }
      var outcome = BundlingRules.bundleOutcome(order.status(), today, order.shipDate());
      var reason = BundlingRules.refusalOf(outcome);
      if (reason != null) {
        return Result.refused(reason, order.status());
      }
      selected.add(order);
    }
    // ③ 全受注と入荷分を、取引の中で読み直し、割り当て直す。
    var all = orders.listByShipDate(OrderStates.ACCEPTED, today);
    if (all.stream().anyMatch(order -> !seen.contains(order.orderNumber()))) {
      // 日付の境目などで受付済みが増えた。押さえた単品の範囲を超えるので、戻して読み直してもらう。
      return Result.refused(Refusal.CHANGED_BY_OTHER, new Conflict(null, null, INCREASED));
    }
    requireLocked(all, locked);
    var allocation = planning.planLotAllocation(needsOf(all));
    counts[1] = allocation.allocated().size();
    var missing =
        selected.stream()
            .map(order -> allocation.shortfallOf(order.orderNumber()))
            .flatMap(java.util.Optional::stream)
            .toList();
    if (!missing.isEmpty()) {
      return Result.refused(StockPlanning.MATERIALS_NOT_AVAILABLE, missing);
    }
    // ④ 選んだ受注ごとに、注文番号の順で、入荷分、使用予定、状態、操作の記録を変える。
    for (var order : selected) {
      var allocated = allocation.of(order.orderNumber()).orElseThrow();
      planning.consumeLotsForBundling(actor, order.orderNumber(), allocated.pieces());
      planning.removePlannedUses(order.orderNumber());
      if (!orders.updateStatus(
          order.orderNumber(), order.version(), OrderStates.BUNDLED, null, null)) {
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
              "結束済みにした",
              null));
    }
    return Result.done(
        selected.stream().map(order -> orders.find(order.orderNumber()).orElseThrow()).toList());
  }

  /** 読み直した受注の単品が、押さえた単品の中にあること。なければ内部の失敗にして、全部を戻す。 */
  private static void requireLocked(List<Order> all, Set<String> locked) {
    var used = new HashSet<String>();
    all.forEach(order -> order.materials().forEach(m -> used.add(m.itemCode())));
    if (!locked.containsAll(used)) {
      throw new IllegalStateException("押さえていない単品を使う受注があります。");
    }
  }

  static List<OrderNeed> needsOf(List<Order> all) {
    return all.stream()
        .sorted(Comparator.comparing(Order::orderNumber))
        .map(order ->
            new OrderNeed(
                order.orderNumber(),
                order.materials().stream()
                    .map(m -> new ItemNeed(m.itemCode(), m.quantity()))
                    .toList()))
        .toList();
  }

  private static Result<List<Order>> failed(RuntimeException e, long started) {
    var cause = BusyFailures.causeOf(e);
    if (cause != null) {
      LOG.atInfo()
          .addKeyValue("event", "order.bundle-rejected")
          .addKeyValue("operation", "bundle")
          .addKeyValue("reason", BusyFailures.LOCK_TIMEOUT)
          .addKeyValue("cause", cause)
          .addKeyValue("waitedMillis", Duration.ofNanos(System.nanoTime() - started).toMillis())
          .log("結束を待ちきれず、断りました。");
      return Result.refused(BusyFailures.LOCK_TIMEOUT, cause);
    }
    LOG.atError()
        .addKeyValue("event", "order.bundle-failed")
        .addKeyValue("exception", e.getClass().getName())
        .setCause(e)
        .log("結束の途中で失敗し、全部を取り消しました。");
    throw e;
  }
}
