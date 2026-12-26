package bouquet.stockplanning;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.mapping;
import static java.util.stream.Collectors.toList;

import bouquet.catalog.Catalog;
import bouquet.catalog.CatalogKind;
import bouquet.catalog.Item;
import bouquet.catalog.LockedItem;
import bouquet.shared.Actor;
import bouquet.shared.BusinessCalendar;
import bouquet.shared.FieldErrors;
import bouquet.shared.Result;
import bouquet.shared.TimeOrderedIds;
import bouquet.shared.database.Transactions;
import bouquet.stockplanning.StockLot.Origin;
import bouquet.stockplanning.calculation.Arrival;
import bouquet.stockplanning.calculation.AvailableLot;
import bouquet.stockplanning.calculation.DisposalRates;
import bouquet.stockplanning.calculation.ForecastCalculator;
import bouquet.stockplanning.calculation.ItemNeed;
import bouquet.stockplanning.calculation.Lot;
import bouquet.stockplanning.calculation.LotAllocation;
import bouquet.stockplanning.calculation.LotAllocator;
import bouquet.stockplanning.calculation.OrderNeed;
import bouquet.stockplanning.calculation.ShipJudgement;
import bouquet.stockplanning.calculation.ShipJudgement.Judgement;
import bouquet.stockplanning.calculation.Shortage;
import bouquet.stockplanning.calculation.ShortageCalculator;
import bouquet.stockplanning.calculation.Use;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

/**
 * 在庫、使用予定、入荷予定（K5）。
 *
 * <p>在庫と予定を変える呼び出しは、単品の行をコードの順に押さえてから読み書きする（BR4.5、NFR7.2）。
 */
@Service
public class StockPlanning {
  public static final String FUTURE_ARRIVAL_DATE = "future-arrival-date";

  private static final int MAX_DAYS = 90;
  private static final int MAX_DAYS_AHEAD = 365;
  private static final int FIRST_VERSION = 1;
  private static final String QUANTITY_MESSAGE = "1 以上の本数を入れてください。";
  private static final String ITEM_MESSAGE = "登録されている単品を選んでください。";

  /** 使用予定と入荷予定を届けるのは、ほかの部品の処理の一部である（K5 は操作する人を受け取らない）。 */
  private static final Actor PLANNING = Actor.system("stock-planning");

  private final StockStore store;
  private final Catalog catalog;
  private final Transactions transactions;
  private final BusinessCalendar calendar;
  private final TimeOrderedIds ids;
  private final Clock clock;
  private final StockMovements movements;

  StockPlanning(
      StockStore store,
      Catalog catalog,
      Transactions transactions,
      BusinessCalendar calendar,
      TimeOrderedIds ids,
      Clock clock,
      StockMovements movements) {
    this.movements = movements;
    this.store = store;
    this.catalog = catalog;
    this.transactions = transactions;
    this.calendar = calendar;
    this.ids = ids;
    this.clock = clock;
  }

  // ---- 入荷分 ----

  /** 入荷分を足し、増減の記録を 1 件残す。期限は、今の品質維持可能日数で決める。 */
  public Result<StockLot> receiveLot(Actor actor, NewLot input) {
    var today = calendar.today();
    if (input.arrivalDate().isAfter(today)) {
      return Result.refused(FUTURE_ARRIVAL_DATE);
    }
    return transactions.runChangingStock(
        actor,
        () -> {
          var locked = catalog.lockItems(List.of(input.itemCode()));
          var errors = checkLot(input, locked);
          if (!errors.isEmpty()) {
            return errors.toResult();
          }
          var lot = newLot(input, locked.getFirst().shelfLifeDays());
          store.insertLot(lot);
          store.insertChange(
              new StockChange(
                  ids.next(),
                  lot.lotId(),
                  lot.origin() == Origin.PURCHASE
                      ? StockChange.Kind.RECEIVED
                      : StockChange.Kind.INITIAL,
                  lot.receivedQuantity(),
                  0,
                  lot.receivedQuantity(),
                  today,
                  actor.isStaff() ? actor.id() : null,
                  clock.instant(),
                  null));
          catalog.markUsed(CatalogKind.ITEM, lot.itemCode());
          return Result.done(lot);
        });
  }

  private static FieldErrors checkLot(NewLot input, List<LockedItem> locked) {
    var errors = new FieldErrors();
    if (locked.isEmpty()) {
      errors.add("itemCode", ITEM_MESSAGE);
    }
    if (input.quantity() < 1) {
      errors.add("quantity", QUANTITY_MESSAGE);
    }
    if ((input.origin() == Origin.PURCHASE) != (input.purchaseNumber() != null)) {
      errors.add("purchaseNumber", "発注番号は、発注した入荷分だけに、必ず付けてください。");
    }
    return errors;
  }

  private StockLot newLot(NewLot input, int shelfLifeDays) {
    return new StockLot(
        ids.next(),
        input.itemCode(),
        input.arrivalDate(),
        input.arrivalDate().plusDays(shelfLifeDays),
        input.quantity(),
        input.quantity(),
        input.origin(),
        input.purchaseNumber(),
        FIRST_VERSION);
  }

  // ---- 使用予定 ----

  /** 受注の使用予定を全部置き換え、入れた件数を返す。足りるかどうかは判定しない。 */
  public Result<Integer> putPlannedUses(
      String orderNumber, LocalDate shipDate, List<ItemQuantity> uses) {
    return transactions.runChangingStock(
        PLANNING,
        () -> {
          var existing = lockForOrder(orderNumber, uses);
          var errors = checkUses(uses, existing);
          if (!errors.isEmpty()) {
            return errors.toResult();
          }
          store.deletePlannedUses(orderNumber);
          for (var use : uses) {
            store.insertPlannedUse(ids.next(), orderNumber, shipDate, use);
            catalog.markUsed(CatalogKind.ITEM, use.itemCode());
          }
          return Result.done(uses.size());
        });
  }

  /** 受注の使用予定を消し、消した件数を返す。なくても失敗にしない。 */
  public Result<Integer> removePlannedUses(String orderNumber) {
    return transactions.runChangingStock(
        PLANNING,
        () -> {
          lockForOrder(orderNumber, List.of());
          return Result.done(store.deletePlannedUses(orderNumber));
        });
  }

  private Set<String> lockForOrder(String orderNumber, List<ItemQuantity> uses) {
    var codes = new HashSet<>(store.findItemsOfOrder(orderNumber));
    uses.forEach(use -> codes.add(use.itemCode()));
    var locked = lock(codes);
    requireLocked(locked, store.findItemsOfOrder(orderNumber), orderNumber);
    return locked;
  }

  private static FieldErrors checkUses(List<ItemQuantity> uses, Set<String> existing) {
    var errors = new FieldErrors();
    var seen = new HashSet<String>();
    for (var i = 0; i < uses.size(); i++) {
      var use = uses.get(i);
      if (!existing.contains(use.itemCode())) {
        errors.add("uses[%d].itemCode".formatted(i), ITEM_MESSAGE);
      } else if (!seen.add(use.itemCode())) {
        errors.add("uses[%d].itemCode".formatted(i), "同じ単品は 1行にまとめてください。");
      }
      if (use.quantity() < 1) {
        errors.add("uses[%d].quantity".formatted(i), QUANTITY_MESSAGE);
      }
    }
    return errors;
  }

  // ---- 届け日の判定（K7。U5 が足した） ----

  /** 判定が先を見る日数。出荷日を使うことで生じる不足は、その日から先に現れる。 */
  private static final int JUDGEMENT_HORIZON_DAYS = 90;

  /** 受けられないときの理由。details は {@link Judgement}。 */
  public static final String MATERIALS_NOT_AVAILABLE = "materials-not-available";

  /**
   * 出荷日に、使う単品と本数を受けられるかを判定する（K7）。
   *
   * @param excludeOrderNumber この受注の今の使用予定を外して判定する。ない受注なら何も外さない
   */
  public Judgement judgeShipDate(
      List<ItemQuantity> uses, LocalDate shipDate, @Nullable String excludeOrderNumber) {
    var today = calendar.today();
    var codes =
        uses.stream().map(ItemQuantity::itemCode).collect(Collectors.toCollection(TreeSet::new));
    if (codes.isEmpty()) {
      return Judgement.ACCEPTABLE;
    }
    return transactions.readAtOnePoint(() -> {
      var base = baseWithout(readPlans(codes, today), excludeOrderNumber, today);
      return judgeOn(base, uses, shipDate, today);
    });
  }

  /**
   * 出荷日の範囲の、すべての日の判定（K7）。暦と、近い日の案内に使う。
   *
   * <p>単品ごとの在庫予定は 1 回だけ読み、すべての日の判定を、その材料を使って同じ計算の中で行う。日ごとに読み直さない。
   */
  public List<DatedJudgement> judgeShipDates(
      List<ItemQuantity> uses, LocalDate from, LocalDate to, @Nullable String excludeOrderNumber) {
    var today = calendar.today();
    var codes =
        uses.stream().map(ItemQuantity::itemCode).collect(Collectors.toCollection(TreeSet::new));
    if (to.isBefore(from)) {
      return List.of();
    }
    if (codes.isEmpty()) {
      return from.datesUntil(to.plusDays(1))
          .map(date -> new DatedJudgement(date, Judgement.ACCEPTABLE))
          .toList();
    }
    return transactions.readAtOnePoint(() -> {
      var base = baseWithout(readPlans(codes, today), excludeOrderNumber, today);
      var baseline = new HashMap<LocalDate, List<Shortage>>();
      return from.datesUntil(to.plusDays(1))
          .map(date -> new DatedJudgement(date, judgeOn(base, uses, date, today, baseline)))
          .toList();
    });
  }

  /**
   * 単品を押さえてから判定し、受けられれば、注文番号の使用予定を置き換える（K7）。判定と登録の間に、ほかの操作を入れない。
   *
   * <p>呼んだ側のまとまりの中で動く。受けられなければ、何も変えずに materials-not-available で断る。
   */
  public Result<Integer> reserveUses(
      String orderNumber, LocalDate shipDate, List<ItemQuantity> uses) {
    return transactions.runChangingStock(
        PLANNING,
        () -> {
          var codes = uses.stream().map(ItemQuantity::itemCode).collect(Collectors.toSet());
          // 判定の前に、使う単品と、この受注の今の単品をコードの順に押さえる。
          lockForOrder(orderNumber, uses);
          var judgement = judgeShipDate(uses, shipDate, orderNumber);
          if (!judgement.acceptable()) {
            return Result.refused(MATERIALS_NOT_AVAILABLE, judgement);
          }
          return codes.isEmpty() ? Result.done(0) : putPlannedUses(orderNumber, shipDate, uses);
        });
  }

  /** 受注の今の使用予定の単品コード（K7。U6 が足した）。押さえずに読む。呼んだ側が、押さえた単品の集合と比べるために使う。 */
  public List<String> plannedItemsOf(String orderNumber) {
    return store.findItemsOfOrder(orderNumber);
  }

  // ---- 結束の入荷分の割り当て（U7。K5） ----

  /**
   * 受注ごとの単品と本数から、使う入荷分の割り当てを計算する（BR40.2）。読み取りだけで、何も変えず、取引を使わない。
   *
   * <p>結束指示の表示と、結束の確定が、同じ入力から同じ割り当てを得るために、同じ計算を使う。
   *
   * @param orders 注文番号の順に並べた受注
   */
  public LotAllocation planLotAllocation(List<OrderNeed> orders) {
    var codes =
        orders.stream()
            .flatMap(order -> order.needs().stream())
            .map(ItemNeed::itemCode)
            .collect(Collectors.toCollection(TreeSet::new));
    if (codes.isEmpty()) {
      return new LotAllocation(List.of(), List.of());
    }
    var lots =
        store.readRemainingLots(codes).stream()
            .map(lot ->
                new AvailableLot(
                    lot.lotId(),
                    lot.itemCode(),
                    lot.arrivalDate(),
                    lot.expiryDate(),
                    lot.remainingQuantity()))
            .toList();
    return LotAllocator.allocate(calendar.today(), orders, lots);
  }

  /**
   * 割り当てのとおりに、入荷分の残りを減らし、種類 bundled の在庫の増減（受注番号つき）を入荷分ごとに足す（BR40.4）。
   *
   * <p>呼んだ側の取引の中だけで動く（取引の外から呼ぶと、内部の失敗にする）。単品の行は、呼んだ側が先に押さえておく。
   */
  public void consumeLotsForBundling(
      Actor actor, String orderNumber, List<bouquet.stockplanning.calculation.LotPiece> pieces) {
    if (!org.springframework.transaction.support.TransactionSynchronizationManager
        .isActualTransactionActive()) {
      throw new IllegalStateException("結束の入荷分の消費は、取引の中だけで行えます。");
    }
    var today = calendar.today();
    for (var piece : pieces) {
      var lot =
          store
              .lockLot(piece.lotId())
              .orElseThrow(() -> new IllegalStateException("入荷分がありません: " + piece.lotId()));
      if (piece.quantity() < 1 || lot.remainingQuantity() < piece.quantity()) {
        throw new IllegalStateException("入荷分の残りが足りません: " + piece.lotId());
      }
      if (!store.updateLot(
          lot.lotId(), lot.remainingQuantity() - piece.quantity(), lot.version())) {
        throw new IllegalStateException("入荷分が、読んだ後に変わりました: " + piece.lotId());
      }
      store.insertBundledChange(
          ids.next(),
          lot.lotId(),
          -piece.quantity(),
          lot.remainingQuantity(),
          today,
          orderNumber,
          actor.isStaff() ? actor.id() : null,
          clock.instant());
    }
  }

  /** 出荷日が今日以降の受注ごとの、使用予定の行数と本数（K7）。確認用の番号（CHECK-）は含めない。 */
  public List<PlannedUseTotal> plannedUseTotals(LocalDate today) {
    return store.readUseTotals(today);
  }

  private Plans baseWithout(Plans plans, @Nullable String excludeOrderNumber, LocalDate today) {
    if (excludeOrderNumber == null) {
      return plans;
    }
    var removed =
        store.readUsesOfOrder(excludeOrderNumber).stream()
            .filter(use -> !use.shipDate().isBefore(today))
            .toList();
    return plans.with(PlanChange.none(), removed);
  }

  private static Judgement judgeOn(
      Plans base, List<ItemQuantity> uses, LocalDate shipDate, LocalDate today) {
    return judgeOn(base, uses, shipDate, today, new HashMap<>());
  }

  /**
   * 1 つの出荷日の判定。変える前の不足は、先を見る範囲の起点ごとに 1 回だけ計算する。
   *
   * @param baseline 起点の日ごとの、変える前の不足。同じ呼び出しの中で使い回す
   */
  private static Judgement judgeOn(
      Plans base,
      List<ItemQuantity> uses,
      LocalDate shipDate,
      LocalDate today,
      Map<LocalDate, List<Shortage>> baseline) {
    var added =
        uses.stream()
            .map(use -> new PlannedUse("", use.itemCode(), shipDate, use.quantity()))
            .toList();
    var change = new PlanChange(added, null, List.of(), List.of());
    var before =
        baseline.computeIfAbsent(
            shipDate, date -> base.shortages(today, date, JUDGEMENT_HORIZON_DAYS, Map.of()));
    var after =
        base.with(change, List.of()).shortages(today, shipDate, JUDGEMENT_HORIZON_DAYS, Map.of());
    return ShipJudgement.judge(today, before, after);
  }

  // ---- 入荷予定 ----

  /** 入荷予定を入れる。同じ発注番号があれば置き換える。 */
  public Result<PlannedArrival> putPlannedArrival(PlannedArrival arrival) {
    return transactions.runChangingStock(
        PLANNING,
        () -> {
          var existing = lockForPurchase(arrival.purchaseNumber(), Set.of(arrival.itemCode()));
          var errors = new FieldErrors();
          if (!existing.contains(arrival.itemCode())) {
            errors.add("itemCode", ITEM_MESSAGE);
          }
          if (arrival.quantity() < 1) {
            errors.add("quantity", QUANTITY_MESSAGE);
          }
          if (!errors.isEmpty()) {
            return errors.toResult();
          }
          store.deletePlannedArrival(arrival.purchaseNumber());
          store.insertPlannedArrival(arrival);
          catalog.markUsed(CatalogKind.ITEM, arrival.itemCode());
          return Result.done(arrival);
        });
  }

  /** 入荷予定を消し、消した件数を返す。なくても失敗にしない。 */
  public Result<Integer> removePlannedArrival(String purchaseNumber) {
    return transactions.runChangingStock(
        PLANNING,
        () -> {
          lockForPurchase(purchaseNumber, Set.of());
          return Result.done(store.deletePlannedArrival(purchaseNumber));
        });
  }

  private Set<String> lockForPurchase(String purchaseNumber, Set<String> newItems) {
    var codes = new HashSet<>(store.findItemsOfPurchase(purchaseNumber));
    codes.addAll(newItems);
    var locked = lock(codes);
    requireLocked(locked, store.findItemsOfPurchase(purchaseNumber), purchaseNumber);
    return locked;
  }

  private Set<String> lock(Set<String> itemCodes) {
    var locked = new HashSet<String>();
    catalog.lockItems(itemCodes).forEach(item -> locked.add(item.itemCode()));
    return locked;
  }

  /** 待つ間に予定が別の単品に変わっていたら、押さえていない単品を変えないために止める。 */
  private static void requireLocked(Set<String> locked, List<String> current, String number) {
    if (!locked.containsAll(current)) {
      throw new IllegalStateException("待つ間に、予定の単品が変わりました: " + number);
    }
  }

  // ---- 在庫予定 ----

  /**
   * 日別の在庫予定を、単品コードの順に返す。
   *
   * @param itemCodes null なら全部の単品。ないコードは含めない
   * @param from 返す最初の日。今日から 365 日後まで
   * @param days 返す日数。1 から 90
   */
  public Result<List<ItemForecast>> getForecast(
      @Nullable Collection<String> itemCodes, LocalDate from, int days) {
    var today = calendar.today();
    var errors = checkWindow(today, from, days);
    if (!errors.isEmpty()) {
      return errors.toResult();
    }
    if (itemCodes != null && itemCodes.isEmpty()) {
      return Result.done(List.of());
    }
    var plans = transactions.readAtOnePoint(() -> readPlans(itemCodes, today));
    return Result.done(plans.forecast(today, from, days));
  }

  private Plans readPlans(@Nullable Collection<String> itemCodes, LocalDate today) {
    return new Plans(
        catalog.getItems(itemCodes),
        store.readRemainingLots(itemCodes).stream().collect(groupingBy(StockLot::itemCode)),
        store.readArrivalsFrom(today, itemCodes).stream()
            .collect(groupingBy(PlannedArrival::itemCode)),
        store.readUsesFrom(today, itemCodes).stream()
            .collect(
                groupingBy(
                    DailyUse::itemCode,
                    mapping(use -> new Use(use.shipDate(), use.quantity()), toList()))));
  }

  // ---- U3 が足す呼び出し ----

  /** 使い始めの在庫を登録する。1 回に 1 単品。 */
  public Result<Recorded> registerInitialStock(Actor actor, InitialStock input) {
    return movements.registerInitialStock(actor, input);
  }

  /** 廃棄を記録する。取り消しはない。 */
  public Result<Recorded> disposeLot(Actor actor, Disposal input) {
    return movements.disposeLot(actor, input);
  }

  /** 在庫数を修正する。 */
  public Result<Recorded> correctLot(Actor actor, Correction input) {
    return movements.correctLot(actor, input);
  }

  /** 廃棄率を集計する。両端の日を含む。 */
  public Result<DisposalRateReport> getDisposalRates(
      @Nullable LocalDate from, @Nullable LocalDate to) {
    var errors = new FieldErrors();
    if (from == null) {
      errors.add("from", "期間の始めの日を入れてください。");
    }
    if (to == null) {
      errors.add("to", "期間の終わりの日を入れてください。");
    }
    if (from != null && to != null && from.isAfter(to)) {
      errors.add("from", "期間の始めは、終わりより前の日にしてください。");
    }
    if (!errors.isEmpty() || from == null || to == null) {
      return errors.toResult();
    }
    return Result.done(
        transactions.readAtOnePoint(() -> {
          var received = store.sumReceived(from, to);
          var disposed = store.sumDisposed(from, to);
          var codes = new TreeSet<String>(received.keySet());
          codes.addAll(disposed.keySet());
          var names =
              codes.isEmpty()
                  ? Map.<String, String>of()
                  : catalog.getItems(codes).stream()
                      .collect(Collectors.toMap(Item::itemCode, Item::name));
          var rows =
              codes.stream()
                  .map(code ->
                      rateRow(
                          code,
                          names.getOrDefault(code, code),
                          received.getOrDefault(code, 0),
                          disposed.getOrDefault(code, 0)))
                  .toList();
          var receivedTotal = rows.stream().mapToInt(RateRow::receivedQuantity).sum();
          var disposedTotal = rows.stream().mapToInt(RateRow::disposedQuantity).sum();
          return new DisposalRateReport(
              from, to, rateRow(null, "全体", receivedTotal, disposedTotal), rows);
        }));
  }

  private static RateRow rateRow(@Nullable String code, String name, int received, int disposed) {
    return new RateRow(code, name, received, disposed, DisposalRates.rate(received, disposed));
  }

  /** 不足の一覧（K6）。間に合わないものを先に、次に発注の最終日の近い順に返す。 */
  public Result<List<Shortage>> listShortages(
      @Nullable Collection<String> itemCodes, LocalDate from, int days) {
    var today = calendar.today();
    var errors = checkWindow(today, from, days);
    if (!errors.isEmpty()) {
      return errors.toResult();
    }
    if (itemCodes != null && itemCodes.isEmpty()) {
      return Result.done(List.of());
    }
    return Result.done(
        transactions.readAtOnePoint(() -> {
          var plans = readPlans(itemCodes, today);
          // 不足は 1 回だけ計算し、間に合わないものにだけ受注の番号を足す（計算の重複を避ける）。
          var found = plans.shortages(today, from, days, Map.of());
          var orders = readOrders(today, List.of(found));
          return ShortageCalculator.ordered(
              found.stream().map(shortage -> withOrders(shortage, orders)).toList());
        }));
  }

  private static Shortage withOrders(
      Shortage shortage, Map<String, Map<LocalDate, List<String>>> orders) {
    if (shortage.inTime()) {
      return shortage;
    }
    var affected =
        orders.getOrDefault(shortage.itemCode(), Map.of()).getOrDefault(shortage.date(), List.of());
    return new Shortage(
        shortage.itemCode(),
        shortage.date(),
        shortage.quantity(),
        shortage.orderDeadline(),
        false,
        affected.stream().sorted().toList());
  }

  /** 試算（K6）。何も保存せず、変える前と後を単品ごとに並べる。 */
  public Result<List<SimulationResult>> simulate(
      Collection<String> itemCodes, PlanChange change, LocalDate from, int days) {
    var today = calendar.today();
    var errors = checkWindow(today, from, days);
    if (!errors.isEmpty()) {
      return errors.toResult();
    }
    if (itemCodes.isEmpty()) {
      return Result.done(List.of());
    }
    return Result.done(
        transactions.readAtOnePoint(() -> {
          var before = readPlans(itemCodes, today);
          var removed =
              change.removeUsesOfOrder() == null
                  ? List.<PlannedUse>of()
                  : store.readUsesOfOrder(change.removeUsesOfOrder());
          var after = before.with(change, removed);
          var late =
              List.of(
                  before.shortages(today, from, days, Map.of()),
                  after.shortages(today, from, days, Map.of()));
          var orders = readOrders(today, late);
          var afterOrders = after.ordersAfter(orders, change);
          return before.items().stream()
              .map(item ->
                  new SimulationResult(
                      item.itemCode(),
                      before.outcome(item, today, from, days, orders),
                      after.outcome(item, today, from, days, afterOrders)))
              .toList();
        }));
  }

  /** 間に合わない不足がある単品の分だけ、その日にその単品を使う受注の番号を読む（BR17.2）。 */
  private Map<String, Map<LocalDate, List<String>>> readOrders(
      LocalDate today, List<List<Shortage>> found) {
    var lateItems =
        found.stream()
            .flatMap(List::stream)
            .filter(shortage -> !shortage.inTime())
            .map(Shortage::itemCode)
            .collect(Collectors.toCollection(TreeSet::new));
    var orders = new HashMap<String, Map<LocalDate, List<String>>>();
    for (var use : store.readOrderNumbers(lateItems, today)) {
      orders
          .computeIfAbsent(use.itemCode(), code -> new HashMap<>())
          .computeIfAbsent(use.shipDate(), date -> new ArrayList<>())
          .add(use.orderNumber());
    }
    return orders;
  }

  private static FieldErrors checkWindow(LocalDate today, LocalDate from, int days) {
    var errors = new FieldErrors();
    if (from.isBefore(today) || from.isAfter(today.plusDays(MAX_DAYS_AHEAD))) {
      errors.add("from", "今日から 365日後までの日付を入れてください。");
    }
    errors.requireRange("days", days, 1, MAX_DAYS);
    return errors;
  }

  /** 期限が来た入荷分（S3-2）。 */
  public bouquet.shared.Page<ExpiredLot> listExpiredLots(int pageNumber) {
    return movements.listExpiredLots(pageNumber);
  }

  /** 期限が来た入荷分の数。 */
  public int countExpiredLots() {
    return movements.countExpiredLots();
  }

  /** 単品の、残りのある入荷分（S3-3）。 */
  public List<StockLot> listLots(String itemCode) {
    return movements.listLots(itemCode);
  }

  /** 入荷分 1 つ。 */
  public java.util.Optional<StockLot> findLot(String lotId) {
    return movements.findLot(lotId);
  }

  /** 単品に残っているものの数。出荷日や予定日を過ぎたものも含める。 */
  public ItemCounts getItemCounts(String itemCode) {
    return store.countItem(itemCode);
  }

  /** 同じ時点で読んだ、計算の材料。単品コードで引く。 */
  private record Plans(
      List<Item> items,
      Map<String, List<StockLot>> lots,
      Map<String, List<PlannedArrival>> arrivals,
      Map<String, List<Use>> uses) {

    /** 単品ごとの不足を、日付の順に並べて返す。 */
    List<Shortage> shortages(
        LocalDate today,
        LocalDate from,
        int days,
        Map<String, Map<LocalDate, List<String>>> orders) {
      return items.stream()
          .flatMap(item -> outcome(item, today, from, days, orders).shortages().stream())
          .toList();
    }

    Outcome outcome(
        Item item,
        LocalDate today,
        LocalDate from,
        int days,
        Map<String, Map<LocalDate, List<String>>> orders) {
      var daily = forecastOf(item, today, from, days).days();
      return new Outcome(
          ShortageCalculator.shortages(
              item.itemCode(),
              today,
              item.leadTimeDays(),
              daily,
              orders.getOrDefault(item.itemCode(), Map.of())),
          ShortageCalculator.wasted(daily));
    }

    /** もし変えたら、の材料。読んだ材料は変えない。 */
    Plans with(PlanChange change, List<PlannedUse> removedUses) {
      var codes = items.stream().map(Item::itemCode).collect(Collectors.toSet());
      var newUses = new HashMap<String, List<Use>>();
      uses.forEach((code, list) -> newUses.put(code, new ArrayList<>(list)));
      for (var use : removedUses) {
        if (codes.contains(use.itemCode())) {
          newUses
              .computeIfAbsent(use.itemCode(), code -> new ArrayList<>())
              .add(new Use(use.shipDate(), -use.quantity()));
        }
      }
      for (var use : change.addUses()) {
        if (codes.contains(use.itemCode())) {
          newUses
              .computeIfAbsent(use.itemCode(), code -> new ArrayList<>())
              .add(new Use(use.shipDate(), use.quantity()));
        }
      }
      var replaced = new HashSet<>(change.removeArrivals());
      change.putArrivals().forEach(arrival -> replaced.add(arrival.purchaseNumber()));
      var newArrivals = new HashMap<String, List<PlannedArrival>>();
      arrivals.forEach((code, list) ->
          newArrivals.put(
              code,
              list.stream()
                  .filter(arrival -> !replaced.contains(arrival.purchaseNumber()))
                  .collect(Collectors.toCollection(ArrayList::new))));
      for (var arrival : change.putArrivals()) {
        if (codes.contains(arrival.itemCode())) {
          newArrivals.computeIfAbsent(arrival.itemCode(), code -> new ArrayList<>()).add(arrival);
        }
      }
      return new Plans(items, lots, newArrivals, newUses);
    }

    /** 変えた後の、その日にその単品を使う受注の番号。除く受注を外し、足す受注を加える。 */
    Map<String, Map<LocalDate, List<String>>> ordersAfter(
        Map<String, Map<LocalDate, List<String>>> before, PlanChange change) {
      var after = new HashMap<String, Map<LocalDate, List<String>>>();
      before.forEach((code, byDate) -> {
        var copy = new HashMap<LocalDate, List<String>>();
        byDate.forEach((date, numbers) -> copy.put(date, new ArrayList<>(numbers)));
        after.put(code, copy);
      });
      var removed = change.removeUsesOfOrder();
      if (removed != null) {
        after.values().forEach(byDate -> byDate.values().forEach(list -> list.remove(removed)));
      }
      for (var use : change.addUses()) {
        after
            .computeIfAbsent(use.itemCode(), code -> new HashMap<>())
            .computeIfAbsent(use.shipDate(), date -> new ArrayList<>())
            .add(use.orderNumber());
      }
      return after;
    }

    List<ItemForecast> forecast(LocalDate today, LocalDate from, int days) {
      return items.stream().map(item -> forecastOf(item, today, from, days)).toList();
    }

    private ItemForecast forecastOf(Item item, LocalDate today, LocalDate from, int days) {
      var itemLots = lots.getOrDefault(item.itemCode(), List.of());
      var itemArrivals = arrivals.getOrDefault(item.itemCode(), List.of());
      var stock =
          itemLots.stream()
              .map(lot ->
                  new Lot(
                      lot.lotId(), lot.arrivalDate(), lot.expiryDate(), lot.remainingQuantity()))
              .toList();
      var planned =
          itemArrivals.stream()
              .map(arrival ->
                  new Arrival(
                      arrival.purchaseNumber(), arrival.expectedArrivalDate(), arrival.quantity()))
              .toList();
      return new ItemForecast(
          item,
          ForecastCalculator.expiredUnrecorded(today, stock),
          containsCheckData(itemLots, itemArrivals),
          ForecastCalculator.calculate(
              today,
              from,
              days,
              item.shelfLifeDays(),
              stock,
              planned,
              uses.getOrDefault(item.itemCode(), List.of())));
    }

    /** 確認用の使用予定は、同じ日か後に必ず確認用の入荷予定があるため、ここでは見なくてよい。 */
    private static boolean containsCheckData(List<StockLot> lots, List<PlannedArrival> arrivals) {
      return lots.stream().anyMatch(lot -> CheckData.isCheckNumber(lot.purchaseNumber()))
          || arrivals.stream().anyMatch(one -> CheckData.isCheckNumber(one.purchaseNumber()));
    }
  }
}
