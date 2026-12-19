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
import bouquet.stockplanning.calculation.ForecastCalculator;
import bouquet.stockplanning.calculation.Lot;
import bouquet.stockplanning.calculation.Use;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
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

  StockPlanning(
      StockStore store,
      Catalog catalog,
      Transactions transactions,
      BusinessCalendar calendar,
      TimeOrderedIds ids,
      Clock clock) {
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
                  clock.instant()));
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
    var errors = new FieldErrors();
    if (from.isBefore(today) || from.isAfter(today.plusDays(MAX_DAYS_AHEAD))) {
      errors.add("from", "今日から 365日後までの日付を入れてください。");
    }
    errors.requireRange("days", days, 1, MAX_DAYS);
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
