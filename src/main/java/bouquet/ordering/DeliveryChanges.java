package bouquet.ordering;

import bouquet.catalog.Catalog;
import bouquet.catalog.LockedItem;
import bouquet.operationlog.NewEntry;
import bouquet.operationlog.OperationLog;
import bouquet.ordering.calculation.DeliveryChangeOutcome;
import bouquet.ordering.calculation.DeliveryChangeRules;
import bouquet.ordering.calculation.DeliveryDates;
import bouquet.shared.Actor;
import bouquet.shared.BusinessCalendar;
import bouquet.shared.Conflict;
import bouquet.shared.Refusal;
import bouquet.shared.Result;
import bouquet.shared.database.Transactions;
import bouquet.stockplanning.ItemQuantity;
import bouquet.stockplanning.StockPlanning;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BiFunction;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 届け日の変更と、注文の取り消しの取引（BR36.4、BR37.1 から BR37.3、BR38.2）。
 *
 * <p>共通の門（{@code runChangingStock}。8 席、待ち 5 秒）の中で、次の順に押さえる。確定の門（{@code OrderGate}）は使わない。
 *
 * <ol>
 *   <li>単品の行を、コードの順に押さえる（{@link Catalog#lockItems}）
 *   <li>受注の行を押さえる。版と状態を確かめ、取引の中の今日で範囲を確かめ直す
 *   <li>押さえた単品の集合と、受注の使用予定の単品の集合を比べる。違えば内部の失敗にして、全部を戻す
 *   <li>使用予定を動かす（変更）か外す（取り消し）
 *   <li>受注を変える
 *   <li>履歴（変更だけ）と操作の記録を足す
 * </ol>
 */
@Service
class DeliveryChanges {
  private static final Logger LOG = LoggerFactory.getLogger(DeliveryChanges.class);

  static final String CHANGED_KIND = "order.delivery-date-changed";
  static final String CANCELLED_KIND = "order.cancelled";

  private final OrderStore orders;
  private final DeliveryChangeStore history;
  private final Catalog catalog;
  private final StockPlanning planning;
  private final OperationLog operationLog;
  private final Transactions transactions;
  private final BusinessCalendar calendar;
  private final Clock clock;

  DeliveryChanges(
      OrderStore orders,
      DeliveryChangeStore history,
      Catalog catalog,
      StockPlanning planning,
      OperationLog operationLog,
      Transactions transactions,
      BusinessCalendar calendar,
      Clock clock) {
    this.orders = orders;
    this.history = history;
    this.catalog = catalog;
    this.planning = planning;
    this.operationLog = operationLog;
    this.transactions = transactions;
    this.calendar = calendar;
    this.clock = clock;
  }

  /** 届け日を変える。成功したら、変えた後の受注を返す。 */
  Result<Order> change(Actor actor, String orderNumber, LocalDate newDate, int version) {
    var started = System.nanoTime();
    var timing = new long[2];
    Result<Order> result;
    try {
      result =
          transactions.runChangingStock(
              actor, () -> timed(timing, () -> inChange(actor, orderNumber, newDate, version)));
    } catch (RuntimeException e) {
      return failed(e, "change", "order.change-failed", orderNumber, started);
    }
    var millis = Duration.ofNanos(System.nanoTime() - started).toMillis();
    if (result.isDone()) {
      LOG.atInfo()
          .addKeyValue("event", "order.delivery-changed")
          .addKeyValue("orderNumber", orderNumber)
          .addKeyValue("staffId", actor.id())
          .addKeyValue("millis", millis)
          .addKeyValue("waitMillis", Duration.ofNanos(timing[0] - started).toMillis())
          .addKeyValue("txMillis", Duration.ofNanos(timing[1]).toMillis())
          .log("届け日を変更しました。");
    } else {
      rejected(actor, "change", orderNumber, result.refusal().reason(), millis);
    }
    return result;
  }

  /** 取引の中の仕事を測る。{@code timing[0]} に始まった時刻、{@code timing[1]} に中の時間（ナノ秒）を入れる。 */
  private static <T> T timed(long[] timing, java.util.function.Supplier<T> work) {
    timing[0] = System.nanoTime();
    try {
      return work.get();
    } finally {
      timing[1] = System.nanoTime() - timing[0];
    }
  }

  /**
   * 注文を取り消す。成功したら、取り消した後の受注を返す。
   *
   * @param changeStatus 受注の状態を変える入口（{@code Ordering.changeStatus}）。受注の行を押さえて、同じ取引に加わる
   */
  Result<Order> cancel(
      Actor actor,
      String orderNumber,
      int version,
      BiFunction<String, Integer, Result<Order>> changeStatus) {
    var started = System.nanoTime();
    var timing = new long[2];
    Result<Order> result;
    try {
      result =
          transactions.runChangingStock(
              actor,
              () -> timed(timing, () -> inCancel(actor, orderNumber, version, changeStatus)));
    } catch (RuntimeException e) {
      return failed(e, "cancel", "order.cancel-failed", orderNumber, started);
    }
    var millis = Duration.ofNanos(System.nanoTime() - started).toMillis();
    if (result.isDone()) {
      LOG.atInfo()
          .addKeyValue("event", "order.cancel-completed")
          .addKeyValue("orderNumber", orderNumber)
          .addKeyValue("staffId", actor.id())
          .addKeyValue("millis", millis)
          .addKeyValue("waitMillis", Duration.ofNanos(timing[0] - started).toMillis())
          .addKeyValue("txMillis", Duration.ofNanos(timing[1]).toMillis())
          .log("注文を取り消しました。");
    } else {
      rejected(actor, "cancel", orderNumber, result.refusal().reason(), millis);
    }
    return result;
  }

  // ---- 届け日の変更の取引 ----

  private Result<Order> inChange(Actor actor, String orderNumber, LocalDate newDate, int version) {
    var first = orders.find(orderNumber);
    if (first.isEmpty()) {
      return Result.refused(Refusal.NOT_FOUND);
    }
    // ① 単品を、コードの順に先に押さえる。
    var locked = lockItemsOf(first.get());
    // ② 受注の行を押さえて、版、状態、範囲を確かめ直す。
    var found = orders.lock(orderNumber);
    if (found.isEmpty()) {
      return Result.refused(Refusal.NOT_FOUND);
    }
    var order = found.get();
    if (order.version() != version) {
      return Result.refused(Refusal.CHANGED_BY_OTHER, new Conflict(null, null, order));
    }
    var today = calendar.today();
    var outcome =
        DeliveryChangeRules.precheck(order.status(), today, order.deliveryDate(), newDate);
    if (outcome != DeliveryChangeOutcome.CHANGEABLE) {
      return refusalOf(outcome, order, today);
    }
    // ③ 押さえた単品の集合と、使用予定の単品の集合を比べる。
    requireSameItems(locked, orderNumber);
    // ④ 使用予定を、新しい出荷日に動かす。受けられなければ、何も変えずに断る。
    var uses =
        order.materials().stream()
            .map(material -> new ItemQuantity(material.itemCode(), material.quantity()))
            .toList();
    var moved = planning.reserveUses(orderNumber, DeliveryDates.shipDateOf(newDate), uses);
    if (!moved.isDone()) {
      return Result.refused(DeliveryChangeRules.MATERIALS_NOT_AVAILABLE, moved.refusal().details());
    }
    // ⑤ 届け日、出荷日、版を 1 回の更新で変える。
    if (!orders.updateDelivery(orderNumber, version, newDate)) {
      return Result.refused(Refusal.CHANGED_BY_OTHER, new Conflict(null, null, order));
    }
    // ⑥ 履歴と操作の記録を足す。どちらかが失敗すれば、全部が戻る。
    history.append(orderNumber, order.deliveryDate(), newDate, actor.id(), clock.instant());
    // 履歴の時刻は、操作の記録と同じ時計から取る。
    operationLog.appendEntry(
        actor,
        new NewEntry(
            CHANGED_KIND,
            "order",
            orderNumber,
            orderNumber,
            order.customerId(),
            "届け日を %s から %s に変更".formatted(order.deliveryDate(), newDate),
            null));
    return Result.done(orders.find(orderNumber).orElseThrow());
  }

  // ---- 取り消しの取引 ----

  private Result<Order> inCancel(
      Actor actor,
      String orderNumber,
      int version,
      BiFunction<String, Integer, Result<Order>> changeStatus) {
    var first = orders.find(orderNumber);
    if (first.isEmpty()) {
      return Result.refused(Refusal.NOT_FOUND);
    }
    // ① 単品を、コードの順に先に押さえる。
    var locked = lockItemsOf(first.get());
    // ② 受注の行を押さえ、版と状態を確かめて、取り消しに移す。
    var moved = changeStatus.apply(orderNumber, version);
    if (!moved.isDone()) {
      return moved;
    }
    // ③ 単品の集合を確かめて、使用予定を外す。
    requireSameItems(locked, orderNumber);
    planning.removePlannedUses(orderNumber);
    // ④ 操作の記録。注文番号だけが内容。
    var order = moved.value();
    operationLog.appendEntry(
        actor,
        new NewEntry(
            CANCELLED_KIND,
            "order",
            orderNumber,
            orderNumber,
            order.customerId(),
            "注文を取り消し",
            null));
    return moved;
  }

  // ---- 共通の段 ----

  /** 受注の材料の単品を、コードの順に押さえ、押さえた単品の集合を返す。 */
  private Set<String> lockItemsOf(Order order) {
    var codes =
        order.materials().stream()
            .map(OrderMaterial::itemCode)
            .collect(Collectors.toCollection(TreeSet::new));
    return catalog.lockItems(codes).stream()
        .map(LockedItem::itemCode)
        .collect(Collectors.toCollection(TreeSet::new));
  }

  /** 押さえた単品の集合と、使用予定の単品の集合が違えば、内部の失敗にして全部を戻す。使用予定がなければ、比べない。 */
  private void requireSameItems(Set<String> locked, String orderNumber) {
    var planned = new TreeSet<>(planning.plannedItemsOf(orderNumber));
    if (!planned.isEmpty() && !planned.equals(locked)) {
      throw new IllegalStateException("押さえた単品と使用予定の単品が違います: " + orderNumber);
    }
  }

  private static Result<Order> refusalOf(
      DeliveryChangeOutcome outcome, Order order, LocalDate today) {
    var reason = DeliveryChangeRules.refusalOf(outcome);
    return switch (outcome) {
      case NOT_ACCEPTED -> Result.refused(reason, order.status());
      case OUT_OF_RANGE -> Result.refused(reason, DeliveryDates.rangeMessage(today));
      case SAME_DATE -> Result.refused(reason, "今の届け日と同じです。");
      default -> throw new IllegalStateException("確かめの結果が想定外です: " + outcome);
    };
  }

  private static void rejected(
      Actor actor, String operation, String orderNumber, String reason, long millis) {
    LOG.atInfo()
        .addKeyValue("event", "order.change-rejected")
        .addKeyValue("operation", operation)
        .addKeyValue("orderNumber", orderNumber)
        .addKeyValue("staffId", actor.id())
        .addKeyValue("reason", reason)
        .addKeyValue("millis", millis)
        .log("届け日の変更か取り消しを断りました。");
  }

  /** 待ちきれなかった失敗は lock-timeout の断りにし、ほかは例外のまま伝える。 */
  private static Result<Order> failed(
      RuntimeException e, String operation, String event, String orderNumber, long started) {
    var cause = BusyFailures.causeOf(e);
    if (cause != null) {
      LOG.atInfo()
          .addKeyValue("event", "order.change-rejected")
          .addKeyValue("operation", operation)
          .addKeyValue("orderNumber", orderNumber)
          .addKeyValue("reason", BusyFailures.LOCK_TIMEOUT)
          .addKeyValue("cause", cause)
          .addKeyValue("waitedMillis", Duration.ofNanos(System.nanoTime() - started).toMillis())
          .log("届け日の変更か取り消しを待ちきれず、断りました。");
      return Result.refused(BusyFailures.LOCK_TIMEOUT, cause);
    }
    LOG.atError()
        .addKeyValue("event", event)
        .addKeyValue("orderNumber", orderNumber)
        .addKeyValue("exception", e.getClass().getName())
        .setCause(e)
        .log("途中で失敗し、全部を取り消しました。");
    throw e;
  }
}
