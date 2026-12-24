package bouquet.ordering;

import bouquet.catalog.Catalog;
import bouquet.ordering.calculation.DeliveryDates;
import bouquet.shared.BusinessCalendar;
import bouquet.shared.database.BusyException;
import bouquet.shared.database.Transactions;
import bouquet.stockplanning.ItemQuantity;
import bouquet.stockplanning.StockPlanning;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 商品ごとの暦（BR30.1 から BR30.3、K7 の judgeShipDates を 1 回呼ぶ）。
 *
 * <p>計算は、暦の門（6 席、3 秒）の中で、読み取りの取引（文の打ち切り 1.5 秒）で行い、10 秒の覚えを通す。 応答には、日付と選べるかと一言の理由だけを入れる。
 */
@Service
public class CalendarService {
  private static final Logger LOG = LoggerFactory.getLogger(CalendarService.class);

  /** 暦の読み取りの打ち切り。 */
  static final Duration STATEMENT_LIMIT = Duration.ofMillis(1500);

  private final Catalog catalog;
  private final StockPlanning planning;
  private final Transactions transactions;
  private final CalendarGate gate;
  private final CalendarCache cache;
  private final BusinessCalendar calendar;

  CalendarService(
      Catalog catalog,
      StockPlanning planning,
      Transactions transactions,
      CalendarGate gate,
      CalendarCache cache,
      BusinessCalendar calendar) {
    this.catalog = catalog;
    this.planning = planning;
    this.transactions = transactions;
    this.gate = gate;
    this.cache = cache;
    this.calendar = calendar;
  }

  /** 商品の、届け日ごとの暦。商品が注文できなければ、空の暦（計算できた扱い）を返す。 */
  public Calendar getCalendar(String productCode) {
    var today = calendar.today();
    var started = System.nanoTime();
    var found = cache.get(productCode, today, () -> compute(productCode, today));
    LOG.atInfo()
        .addKeyValue("event", "calendar.computed")
        .addKeyValue("millis", Duration.ofNanos(System.nanoTime() - started).toMillis())
        .addKeyValue("hit", found.isHit())
        .log("暦を答えました。");
    return found.calendar();
  }

  private Calendar compute(String productCode, java.time.LocalDate today) {
    try {
      return gate.run(() ->
          transactions.readWithin(
              STATEMENT_LIMIT,
              () -> {
                var product =
                    catalog.listOrderableProducts().stream()
                        .filter(candidate -> candidate.productCode().equals(productCode))
                        .findFirst();
                if (product.isEmpty()) {
                  return new Calendar(productCode, List.of(), true);
                }
                var uses =
                    product.get().recipe().stream()
                        .map(line -> new ItemQuantity(line.itemCode(), line.quantity()))
                        .toList();
                var from = DeliveryDates.shipDateOf(DeliveryDates.earliest(today));
                var to = DeliveryDates.shipDateOf(DeliveryDates.latest(today));
                var days = new ArrayList<Calendar.Day>();
                for (var judged : planning.judgeShipDates(uses, from, to, null)) {
                  var acceptable = judged.judgement().acceptable();
                  days.add(
                      new Calendar.Day(
                          DeliveryDates.deliveryDateOf(judged.shipDate()),
                          acceptable,
                          acceptable ? "" : Calendar.NOT_AVAILABLE));
                }
                return new Calendar(productCode, List.copyOf(days), true);
              }));
    } catch (BusyException e) {
      return Calendar.notComputed(productCode);
    } catch (RuntimeException e) {
      LOG.atError()
          .addKeyValue("event", "calendar.failed")
          .addKeyValue("exception", e.getClass().getName())
          .setCause(e)
          .log("暦を計算できませんでした。");
      return Calendar.notComputed(productCode);
    }
  }
}
