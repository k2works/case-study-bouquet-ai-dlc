package bouquet.ordering;

import bouquet.ordering.calculation.DeliveryChangeRules;
import bouquet.ordering.calculation.OrderLimits;
import bouquet.ordering.calculation.OrderStates;
import bouquet.shared.Actor;
import bouquet.shared.BusinessCalendar;
import bouquet.shared.Conflict;
import bouquet.shared.Page;
import bouquet.shared.Refusal;
import bouquet.shared.Result;
import bouquet.shared.database.Transactions;
import bouquet.stockplanning.StockPlanning;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 受注とその状態（K8）。入口は、注文の確定、取得、履歴、検索、状態の変更、受付済みの受注の合計。
 *
 * <p>得意先の Actor には、自分の受注だけを返す。他人の番号と、ない番号は、同じ断り（not-found）で答える。
 */
@Service
public class Ordering {
  private static final Logger LOG = LoggerFactory.getLogger(Ordering.class);

  public static final String TRANSITION_NOT_ALLOWED = "transition-not-allowed";

  /** 材料が足りず、受けられない（確定の断り）。 */
  public static final String MATERIALS_NOT_AVAILABLE = StockPlanning.MATERIALS_NOT_AVAILABLE;

  private final OrderConfirmation confirmation;
  private final OrderStore store;
  private final OrderSearch search;
  private final OrderNumbers numbers;
  private final Transactions transactions;
  private final BusinessCalendar calendar;
  private final DeliveryChangeReader changeReader;
  private final DeliveryChanges changes;
  private final DeliveryChangeStore changeHistory;

  Ordering(
      OrderConfirmation confirmation,
      OrderStore store,
      OrderSearch search,
      OrderNumbers numbers,
      Transactions transactions,
      BusinessCalendar calendar,
      DeliveryChangeReader changeReader,
      DeliveryChanges changes,
      DeliveryChangeStore changeHistory) {
    this.confirmation = confirmation;
    this.store = store;
    this.search = search;
    this.numbers = numbers;
    this.transactions = transactions;
    this.calendar = calendar;
    this.changeReader = changeReader;
    this.changes = changes;
    this.changeHistory = changeHistory;
  }

  // ---- 届け日の変更と取り消し（U6。社内の担当者だけ） ----

  /** 担当者の確かめ。得意先やログインなしは、何もせずに断る（1 つの関数に集める）。 */
  private static <T> @Nullable Result<T> requireStaff(Actor actor) {
    return actor.isStaff() ? null : Result.refused(Refusal.NOT_LOGGED_IN);
  }

  /** 新しい届け日に変えられるかを調べる（BR36.2）。何も変えない。 */
  public Result<DeliveryChangeCheck> checkDeliveryChange(
      Actor actor, String orderNumber, LocalDate newDate) {
    var denied = Ordering.<DeliveryChangeCheck>requireStaff(actor);
    if (denied != null) {
      return denied;
    }
    try {
      return changeReader.check(actor, orderNumber, newDate);
    } catch (RuntimeException e) {
      return busyOrThrow(e);
    }
  }

  /** 希望の日に近い、変更できる届け日を最大 3 つ示す（BR36.3）。 */
  public Result<List<NearDate>> suggestNearDates(
      Actor actor, String orderNumber, LocalDate wanted) {
    var denied = Ordering.<List<NearDate>>requireStaff(actor);
    if (denied != null) {
      return denied;
    }
    try {
      return changeReader.suggest(orderNumber, wanted);
    } catch (RuntimeException e) {
      return busyOrThrow(e);
    }
  }

  /** 受注の届け日の変更の履歴。新しい順（BR37.2）。 */
  public Result<List<OrderDeliveryChange>> listDeliveryChanges(Actor actor, String orderNumber) {
    var denied = Ordering.<List<OrderDeliveryChange>>requireStaff(actor);
    if (denied != null) {
      return denied;
    }
    if (store.find(orderNumber).isEmpty()) {
      return Result.refused(Refusal.NOT_FOUND);
    }
    return Result.done(changeHistory.list(orderNumber));
  }

  /** 届け日を変える（BR36.4、BR37.1 から BR37.3）。 */
  public Result<Order> changeDeliveryDate(
      Actor actor, String orderNumber, LocalDate newDate, int version) {
    var denied = Ordering.<Order>requireStaff(actor);
    if (denied != null) {
      return denied;
    }
    return changes.change(actor, orderNumber, newDate, version);
  }

  /** 注文を取り消し、使用予定を外す（BR38.2）。 */
  public Result<Order> cancelOrder(Actor actor, String orderNumber, int version) {
    var denied = Ordering.<Order>requireStaff(actor);
    if (denied != null) {
      return denied;
    }
    return changes.cancel(
        actor,
        orderNumber,
        version,
        (number, expected) -> changeStatus(actor, number, OrderStates.CANCELLED, expected));
  }

  /** 履歴と受注のずれ（確認用の命令が数える）。 */
  public List<DeliveryChangeGap> deliveryChangeGaps() {
    var gaps = new ArrayList<DeliveryChangeGap>();
    changeHistory
        .mismatchedOrders()
        .forEach(number -> gaps.add(new DeliveryChangeGap(number, DeliveryChangeGap.MISMATCH)));
    changeHistory
        .chains()
        .forEach((number, links) -> {
          if (!DeliveryChangeRules.isChainIntact(links)) {
            gaps.add(new DeliveryChangeGap(number, DeliveryChangeGap.CHAIN_BROKEN));
          }
        });
    return gaps;
  }

  private static <T> Result<T> busyOrThrow(RuntimeException e) {
    var cause = BusyFailures.causeOf(e);
    if (cause == null) {
      throw e;
    }
    LOG.atInfo()
        .addKeyValue("event", "order.change-rejected")
        .addKeyValue("reason", BusyFailures.LOCK_TIMEOUT)
        .addKeyValue("cause", cause)
        .log("確かめを待ちきれず、断りました。");
    return Result.refused(BusyFailures.LOCK_TIMEOUT, cause);
  }

  /** 注文を確定する（BR31.2）。得意先がログインしてから呼ぶ。 */
  public Result<Confirmed> confirmOrder(Actor actor, OrderRequest request) {
    if (actor.kind() != Actor.Kind.CUSTOMER) {
      return Result.refused(Refusal.NOT_LOGGED_IN);
    }
    var result = confirmation.confirm(actor, request);
    if (result.isDone() && result.value().isDuplicate()) {
      LOG.atInfo()
          .addKeyValue("event", "order.duplicate-submission")
          .addKeyValue("orderNumber", result.value().order().orderNumber())
          .addKeyValue("customerId", actor.id())
          .log("同じ送信の番号に、1 回目の結果を返しました。");
    } else if (!result.isDone()
        && !result.refusal().reason().equals(OrderConfirmation.LOCK_TIMEOUT)) {
      // 待ちきれなかった断りは、待った時間とともに確定の部品が残している。
      LOG.atInfo()
          .addKeyValue("event", "order.rejected")
          .addKeyValue("customerId", actor.id())
          .addKeyValue("reason", result.refusal().reason())
          .log("注文の確定を断りました。");
    }
    return result;
  }

  /** 確かめの画面のための確認。確定はしない。直す点があれば示し、入力は下書きに残す。 */
  public Result<Review> reviewOrder(Actor actor, OrderRequest request) {
    if (actor.kind() != Actor.Kind.CUSTOMER) {
      return Result.refused(Refusal.NOT_LOGGED_IN);
    }
    return confirmation.review(actor, request);
  }

  /** 受注を 1 件読む。得意先には、自分のものだけ。 */
  public Result<Order> getOrder(Actor actor, String orderNumber) {
    var found = store.find(orderNumber);
    if (found.isEmpty() || !canSee(actor, found.get())) {
      return Result.refused(Refusal.NOT_FOUND);
    }
    return Result.done(found.get());
  }

  private static boolean canSee(Actor actor, Order order) {
    return actor.isStaff() || order.customerId().equals(actor.id());
  }

  /** 得意先の履歴。新しい順に 20 件ずつ（BR33.1）。 */
  public Page<Order> listHistory(Actor customer, int pageNumber) {
    return search.history(customer.id(), pageNumber, OrderLimits.HISTORY_PAGE_SIZE);
  }

  /** 受注の検索（社内）。 */
  public Page<Order> searchOrders(Actor actor, OrderCriteria criteria, int pageNumber) {
    if (!actor.isStaff()) {
      throw new IllegalArgumentException("検索は、社内の担当者だけが使えます。");
    }
    return search.search(criteria, pageNumber);
  }

  /**
   * 状態を、移り変わりの表のとおりに変える（BR35.2）。使用予定、在庫、操作の記録は、呼んだ側が同じまとまりで行う。
   *
   * @param version 読んだときの版。今と違えば、何も変えずに断る
   */
  public Result<Order> changeStatus(Actor actor, String orderNumber, String to, int version) {
    return transactions.runInOneTransaction(
        actor,
        () -> {
          var locked = store.lock(orderNumber);
          if (locked.isEmpty()) {
            return Result.refused(Refusal.NOT_FOUND);
          }
          var order = locked.get();
          if (order.version() != version) {
            return Result.refused(Refusal.CHANGED_BY_OTHER, new Conflict(null, null, order));
          }
          var today = calendar.today();
          if (!OrderStates.isKnown(to)
              || !OrderStates.canMove(order.status(), to, today, order.shipDate())) {
            return Result.refused(TRANSITION_NOT_ALLOWED, order.status());
          }
          var shippedOn = to.equals(OrderStates.SHIPPED) ? today : null;
          var couldNotShipOn = to.equals(OrderStates.COULD_NOT_SHIP) ? today : null;
          if (!store.updateStatus(orderNumber, version, to, shippedOn, couldNotShipOn)) {
            return Result.refused(Refusal.CHANGED_BY_OTHER, new Conflict(null, null, order));
          }
          return Result.done(store.find(orderNumber).orElseThrow());
        });
  }

  /** 受付済みで出荷日が today 以降の受注ごとの、材料の行数と本数（確認用の命令が、使用予定と突き合わせる）。 */
  public List<OrderTotal> acceptedTotals(LocalDate today) {
    return store.acceptedTotals(today);
  }

  /** 連番を、受注の表の最大の番号まで進める（U8 が、控えから戻した後に呼ぶ）。進めた後の値。 */
  public long advanceOrderNumberTo() {
    return numbers.advanceOrderNumberTo();
  }
}
