package bouquet.ordering;

import bouquet.ordering.calculation.BundlingRules;
import bouquet.ordering.calculation.DeliveryChangeRules;
import bouquet.ordering.calculation.MonthCount;
import bouquet.ordering.calculation.OrderLimits;
import bouquet.ordering.calculation.OrderStates;
import bouquet.ordering.calculation.RetentionCutoff;
import bouquet.shared.Actor;
import bouquet.shared.BusinessCalendar;
import bouquet.shared.Conflict;
import bouquet.shared.Page;
import bouquet.shared.Refusal;
import bouquet.shared.Result;
import bouquet.shared.database.Transactions;
import bouquet.stockplanning.StockPlanning;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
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
  private final Bundling bundling;
  private final Shipping shipping;
  private final CouldNotShipping couldNotShipping;
  private final BundlingReader bundlingReader;
  private final Clock clock;

  Ordering(
      OrderConfirmation confirmation,
      OrderStore store,
      OrderSearch search,
      OrderNumbers numbers,
      Transactions transactions,
      BusinessCalendar calendar,
      DeliveryChangeReader changeReader,
      DeliveryChanges changes,
      DeliveryChangeStore changeHistory,
      Bundling bundling,
      Shipping shipping,
      CouldNotShipping couldNotShipping,
      BundlingReader bundlingReader,
      Clock clock) {
    this.clock = clock;
    this.bundling = bundling;
    this.shipping = shipping;
    this.couldNotShipping = couldNotShipping;
    this.bundlingReader = bundlingReader;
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

  // ---- 結束と出荷（U7。社内の担当者だけ） ----

  /** 結束指示（BR40.1）。出荷日が今日のときは、使う入荷分も示す。何も変えない。 */
  public Result<BundlingInstruction> getBundlingInstruction(Actor actor, LocalDate shipDate) {
    var denied = Ordering.<BundlingInstruction>requireStaff(actor);
    if (denied != null) {
      return denied;
    }
    try {
      return Result.done(bundlingReader.instruction(shipDate));
    } catch (RuntimeException e) {
      return busyOrThrow(e);
    }
  }

  /** 選んだ受注を結束済みにする（BR40.2 から BR40.5）。全部かゼロ。 */
  public Result<List<Order>> bundleOrders(Actor actor, List<BundlingTarget> targets) {
    var denied = Ordering.<List<Order>>requireStaff(actor);
    if (denied != null) {
      return denied;
    }
    return bundling.bundle(actor, targets);
  }

  /** 選んだ結束済みの受注を、出荷済みにする（BR41.1）。全部かゼロ。 */
  public Result<List<Order>> shipOrders(Actor actor, List<BundlingTarget> targets) {
    var denied = Ordering.<List<Order>>requireStaff(actor);
    if (denied != null) {
      return denied;
    }
    return shipping.ship(actor, targets);
  }

  /** 受付済みの受注を、出荷できずにし、使用予定を外す（BR42.1、BR42.2）。 */
  public Result<Order> markCouldNotShip(Actor actor, String orderNumber, int version) {
    var denied = Ordering.<Order>requireStaff(actor);
    if (denied != null) {
      return denied;
    }
    return couldNotShipping.markCouldNotShip(actor, orderNumber, version);
  }

  /** 出荷できずの月ごとの件数（BR42.3）。0 件の月も含め、新しい月を先に。 */
  public Result<List<MonthCount>> countCouldNotShipByMonth(
      Actor actor, @Nullable YearMonth from, @Nullable YearMonth to) {
    var denied = Ordering.<List<MonthCount>>requireStaff(actor);
    if (denied != null) {
      return denied;
    }
    var end = to == null ? YearMonth.from(calendar.today()) : to;
    var begin = from == null ? BundlingRules.defaultFrom(calendar.today()) : from;
    var problem = BundlingRules.checkMonths(begin, end, calendar.today());
    if (problem != null) {
      return Result.refused(Refusal.INVALID_INPUT, problem);
    }
    try {
      return Result.done(bundlingReader.couldNotShipByMonth(begin, end));
    } catch (RuntimeException e) {
      return busyOrThrow(e);
    }
  }

  /** 出荷できずにした日が、その月の受注（BR42.3）。 */
  public Result<List<Order>> listCouldNotShipOfMonth(Actor actor, YearMonth month) {
    var denied = Ordering.<List<Order>>requireStaff(actor);
    if (denied != null) {
      return denied;
    }
    try {
      return Result.done(bundlingReader.couldNotShipOf(month));
    } catch (RuntimeException e) {
      return busyOrThrow(e);
    }
  }

  /** 出荷日が shipDate の、結束済みの受注（出荷の区切り。届け先つき）。 */
  public Result<List<Order>> listBundledOrders(Actor actor, LocalDate shipDate) {
    var denied = Ordering.<List<Order>>requireStaff(actor);
    if (denied != null) {
      return denied;
    }
    try {
      return Result.done(bundlingReader.bundledOn(shipDate));
    } catch (RuntimeException e) {
      return busyOrThrow(e);
    }
  }

  /** 今日の作業の、結束と出荷の材料（BR43.1、BR43.2）。待ちきれなければ BusyException を投げる（今日の作業が失敗として扱う）。 */
  public ShipmentSummary readShipmentSummary() {
    return bundlingReader.shipmentSummary();
  }

  /** 結束の行と受注のずれ（確認用の命令が数える。BR44.3）。確認用の番号（CHECK-）は数えない。 */
  public List<BundlingGap> bundlingGaps() {
    var gaps = new ArrayList<BundlingGap>();
    store
        .bundleRecordMissing()
        .forEach(n -> gaps.add(new BundlingGap(n, BundlingGap.RECORD_MISSING)));
    store
        .bundleQuantityMismatch()
        .forEach(n -> gaps.add(new BundlingGap(n, BundlingGap.QUANTITY_MISMATCH)));
    store
        .bundleRecordOrphan()
        .forEach(n -> gaps.add(new BundlingGap(n, BundlingGap.RECORD_ORPHAN)));
    store.plannedUseLeft().forEach(n -> gaps.add(new BundlingGap(n, BundlingGap.PLANNED_USE_LEFT)));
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

  /** 連番を、今の値、受注の表の最大の番号、atLeast のいちばん大きいものに進める（U8）。何度行っても同じ。 */
  public long advanceOrderNumberTo(long atLeast) {
    return numbers.advanceOrderNumberTo(atLeast);
  }

  // ---- 個人情報を消す（U8。呼び元は privacy だけ） ----

  /**
   * 期限が過ぎた受注の個人情報を、注文番号の順に limit 件まで消す（BR45.1、BR45.2）。期限の判定は {@link RetentionCutoff} の 1 か所。
   *
   * @param today 今日（日本時間）
   * @param limit 1 回に消す件数の上限
   * @param after この番号より後だけを対象にする。なければ null
   */
  public ExpiredOrdersResult anonymizeExpiredOrders(
      LocalDate today, int limit, @Nullable String after) {
    var cutoff = RetentionCutoff.latestExpiredCountDate(today);
    var erased = store.anonymizeExpired(cutoff, limit, after, clock.instant());
    return new ExpiredOrdersResult(erased, erased.size() >= limit ? erased.getLast() : null);
  }

  /** 得意先のすべての受注（状態を問わない）の個人情報を消し、消した分を含めて全部の注文番号を返す。何度行っても同じ。 */
  public List<String> anonymizeOrdersOfCustomer(String customerId) {
    return store.anonymizeOfCustomer(customerId, clock.instant());
  }

  /** 得意先の、出荷前（受付済みと結束済み）の受注。注文番号の順。 */
  public List<UnshippedOrder> listUnshippedOfCustomer(String customerId) {
    return store.unshippedOfCustomer(customerId);
  }

  /** 得意先の全受注の注文番号（状態を問わない）。個人情報を消す求めの件数を数えるためだけに使う。取引の中では呼ばない。 */
  public List<String> listOrderNumbersOfCustomer(String customerId) {
    return store.orderNumbersOfCustomer(customerId);
  }
}
