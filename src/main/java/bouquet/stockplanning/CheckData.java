package bouquet.stockplanning;

import bouquet.catalog.Catalog;
import bouquet.shared.Actor;
import bouquet.shared.BusinessCalendar;
import bouquet.shared.FieldErrors;
import bouquet.shared.Refusal;
import bouquet.shared.Result;
import bouquet.shared.database.Transactions;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

/**
 * 確認用のデータ（BR6）。この PC の命令だけが使う。
 *
 * <p>入れるときは、後の単位と同じ入口（K5）を通す。増減の記録を消せるのは表の持ち主だけなので、入れる命令も消す命令も、表の持ち主としてつないで動かす。
 */
@Service
public class CheckData {
  public static final String REAL_DATA_EXISTS = "real-data-exists";

  private static final String PREFIX = "CHECK-";
  private static final int SOURCE_SHELF_LIFE_DAYS = 3;

  /** 基準の日の前の日に入荷した分。 */
  private static final int STOCK = 180;

  /** 基準の日からの 6 日分。0 本の日は予定を作らない。 */
  private static final List<Integer> ARRIVALS = List.of(300, 200, 200, 0, 0, 100);

  private static final List<Integer> USES = List.of(50, 80, 20, 400, 170, 40);

  private final StockPlanning planning;
  private final StockStore store;
  private final Catalog catalog;
  private final Transactions transactions;
  private final BusinessCalendar calendar;

  CheckData(
      StockPlanning planning,
      StockStore store,
      Catalog catalog,
      Transactions transactions,
      BusinessCalendar calendar) {
    this.planning = planning;
    this.store = store;
    this.catalog = catalog;
    this.transactions = transactions;
    this.calendar = calendar;
  }

  static boolean isCheckNumber(@Nullable String number) {
    return number != null && number.startsWith(PREFIX);
  }

  /** もとの資料の表と一致しない理由。一致するはずなら空。 */
  public List<String> differencesFromSource(String itemCode, LocalDate baseDate) {
    var reasons = new ArrayList<String>();
    catalog
        .findItem(itemCode)
        .filter(item -> item.shelfLifeDays() != SOURCE_SHELF_LIFE_DAYS)
        .ifPresent(item ->
            reasons.add(
                "品質維持可能日数が 3日ではなく %d日のため、もとの資料の表とは一致しません。".formatted(item.shelfLifeDays())));
    if (!baseDate.equals(calendar.today())) {
      reasons.add("基準の日が今日ではないため、もとの資料の表とは一致しません。");
    }
    return reasons;
  }

  /**
   * 前の確認用のデータを消してから、入れ直す。
   *
   * @param baseDate もとの資料の表の 4 月 1 日に当たる日。今日以前
   */
  public Result<CheckDataCounts> add(Actor actor, String itemCode, LocalDate baseDate) {
    if (baseDate.isAfter(calendar.today())) {
      var errors = new FieldErrors();
      errors.add("from", "今日以前の日付を指定してください。");
      return errors.toResult();
    }
    return transactions.runChangingStock(
        actor,
        () -> {
          if (catalog.lockItems(List.of(itemCode)).isEmpty()) {
            return Result.refused(Refusal.NOT_FOUND);
          }
          if (store.hasNumbersNotStartingWith(PREFIX, itemCode)) {
            return Result.refused(REAL_DATA_EXISTS);
          }
          store.deleteByNumberPrefix(PREFIX, itemCode);
          return insert(actor, itemCode, baseDate);
        });
  }

  private Result<CheckDataCounts> insert(Actor actor, String itemCode, LocalDate baseDate) {
    var number = PREFIX + itemCode + "-";
    var lot =
        new NewLot(itemCode, baseDate.minusDays(1), STOCK, StockLot.Origin.PURCHASE, number + "0");
    // どの値もここで決めたものなので、断られたら作り方の誤りとして例外にし、全部を元に戻す。
    planning.receiveLot(actor, lot).value();
    var uses = 0;
    var arrivals = 0;
    for (var day = 0; day < USES.size(); day++) {
      var date = baseDate.plusDays(day);
      var dayNumber = number + (day + 1);
      if (USES.get(day) > 0) {
        planning
            .putPlannedUses(dayNumber, date, List.of(new ItemQuantity(itemCode, USES.get(day))))
            .value();
        uses++;
      }
      if (ARRIVALS.get(day) > 0) {
        planning
            .putPlannedArrival(new PlannedArrival(dayNumber, itemCode, date, ARRIVALS.get(day)))
            .value();
        arrivals++;
      }
    }
    return Result.done(new CheckDataCounts(1, uses, arrivals));
  }

  /** 確認用のデータだけを、増減の記録も含めて消す。1 件もなくても失敗にしない。 */
  public Result<CheckDataCounts> remove(Actor actor, String itemCode) {
    return transactions.runChangingStock(
        actor,
        () ->
            catalog.lockItems(List.of(itemCode)).isEmpty()
                ? Result.refused(Refusal.NOT_FOUND)
                : Result.done(store.deleteByNumberPrefix(PREFIX, itemCode)));
  }
}
