package bouquet.ordering;

import bouquet.ordering.calculation.DeliveryChangeOutcome;
import bouquet.ordering.calculation.DeliveryChangeRules;
import bouquet.ordering.calculation.DeliveryDates;
import bouquet.shared.Actor;
import bouquet.shared.BusinessCalendar;
import bouquet.shared.Refusal;
import bouquet.shared.Result;
import bouquet.shared.database.Transactions;
import bouquet.stockplanning.ItemQuantity;
import bouquet.stockplanning.StockPlanning;
import bouquet.stockplanning.calculation.ShipJudgement.Blocker;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 届け日を変えられるかの調べと、近い日の案内（BR36.2、BR36.3）。読み取りだけで、何も変えず、押さえを持たない。
 *
 * <p>判定は、暦の門（{@link CalendarGate}。6 席、待ち 3 秒）の中の読み取りの取引で行う。得意先の暦と門を分け合い、新しい門は作らない。 待ちきれなければ {@link
 * bouquet.shared.database.BusyException} を投げる（呼んだ側が lock-timeout にする）。
 */
@Service
class DeliveryChangeReader {
  private static final Logger LOG = LoggerFactory.getLogger(DeliveryChangeReader.class);

  /** 3 秒を超えたら、警告にする。 */
  private static final long SLOW_MILLIS = 3000;

  private final OrderStore orders;
  private final StockPlanning planning;
  private final Transactions transactions;
  private final CalendarGate gate;
  private final BusinessCalendar calendar;

  DeliveryChangeReader(
      OrderStore orders,
      StockPlanning planning,
      Transactions transactions,
      CalendarGate gate,
      BusinessCalendar calendar) {
    this.orders = orders;
    this.planning = planning;
    this.transactions = transactions;
    this.gate = gate;
    this.calendar = calendar;
  }

  /** 新しい届け日に変えられるかを調べる。変えられないときは、近い日も同じ席の中で計算する。 */
  Result<DeliveryChangeCheck> check(Actor actor, String orderNumber, LocalDate newDate) {
    var started = System.nanoTime();
    var found = orders.find(orderNumber);
    if (found.isEmpty()) {
      return Result.refused(Refusal.NOT_FOUND);
    }
    var order = found.get();
    var before =
        DeliveryChangeRules.precheck(
            order.status(), calendar.today(), order.deliveryDate(), newDate);
    var waited = new long[1];
    DeliveryChangeCheck check;
    if (before != DeliveryChangeOutcome.CHANGEABLE) {
      check = result(before, order, newDate, List.of(), List.of());
    } else {
      check = judge(order, newDate, waited);
    }
    var millis = Duration.ofNanos(System.nanoTime() - started).toMillis();
    var builder = millis > SLOW_MILLIS ? LOG.atWarn() : LOG.atInfo();
    builder
        .addKeyValue("event", "order.delivery-change-checked")
        .addKeyValue("orderNumber", orderNumber)
        .addKeyValue("staffId", actor.id())
        .addKeyValue("outcome", check.outcome().name().toLowerCase(java.util.Locale.ROOT))
        .addKeyValue("nearCount", check.nearDates().size())
        .addKeyValue("millis", millis)
        .addKeyValue("waitMillis", Duration.ofNanos(waited[0]).toMillis())
        .log("届け日を変えられるかを調べました。");
    return Result.done(check);
  }

  /** 希望の日に近い、変更できる届け日を最大 3 つ返す。 */
  Result<List<NearDate>> suggest(String orderNumber, LocalDate wanted) {
    var found = orders.find(orderNumber);
    if (found.isEmpty()) {
      return Result.refused(Refusal.NOT_FOUND);
    }
    var order = found.get();
    return Result.done(
        gate.run(() ->
            transactions.readWithin(CalendarService.STATEMENT_LIMIT, () -> near(order, wanted))));
  }

  private DeliveryChangeCheck judge(Order order, LocalDate newDate, long[] waited) {
    var asked = System.nanoTime();
    return gate.run(() ->
        transactions.readWithin(
            CalendarService.STATEMENT_LIMIT,
            () -> {
              waited[0] = System.nanoTime() - asked;
              var judgement =
                  planning.judgeShipDate(
                      usesOf(order), DeliveryDates.shipDateOf(newDate), order.orderNumber());
              if (judgement.acceptable()) {
                return result(
                    DeliveryChangeOutcome.CHANGEABLE, order, newDate, List.of(), List.of());
              }
              return result(
                  DeliveryChangeOutcome.NOT_CHANGEABLE,
                  order,
                  newDate,
                  judgement.blockers(),
                  near(order, newDate));
            }));
  }

  /** 受注の今の割り当てを外して、範囲の全部の日を 1 回で判定し、近い日を選ぶ。 */
  private List<NearDate> near(Order order, LocalDate wanted) {
    var today = calendar.today();
    var judged =
        planning.judgeShipDates(
            usesOf(order),
            DeliveryDates.shipDateOf(DeliveryDates.earliest(today)),
            DeliveryDates.shipDateOf(DeliveryDates.latest(today)),
            order.orderNumber());
    var acceptable =
        judged.stream()
            .filter(dated -> dated.judgement().acceptable())
            .map(dated -> DeliveryDates.deliveryDateOf(dated.shipDate()))
            .toList();
    return DeliveryChangeRules.nearDates(wanted, order.deliveryDate(), acceptable).stream()
        .map(NearDate::new)
        .toList();
  }

  private static List<ItemQuantity> usesOf(Order order) {
    return order.materials().stream()
        .map(material -> new ItemQuantity(material.itemCode(), material.quantity()))
        .toList();
  }

  private static DeliveryChangeCheck result(
      DeliveryChangeOutcome outcome,
      Order order,
      LocalDate newDate,
      List<Blocker> blockers,
      List<NearDate> nearDates) {
    return new DeliveryChangeCheck(
        outcome,
        order.status(),
        order.deliveryDate(),
        newDate,
        order.version(),
        blockers,
        nearDates);
  }
}
