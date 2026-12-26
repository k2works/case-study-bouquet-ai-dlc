package bouquet.ordering;

import bouquet.ordering.BundlingInstruction.LotUse;
import bouquet.ordering.BundlingInstruction.Row;
import bouquet.ordering.calculation.BundlingInstructionRules;
import bouquet.ordering.calculation.InstructionLine;
import bouquet.ordering.calculation.InstructionOrder;
import bouquet.ordering.calculation.MonthCount;
import bouquet.ordering.calculation.MonthlyCounts;
import bouquet.ordering.calculation.OrderStates;
import bouquet.shared.BusinessCalendar;
import bouquet.shared.database.Transactions;
import bouquet.stockplanning.StockPlanning;
import bouquet.stockplanning.calculation.LotAllocation;
import bouquet.stockplanning.calculation.ShortItem;
import java.time.Duration;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 結束指示、出荷の区切り、出荷できずの月ごとの件数、今日の作業の読み取り（BR40.1、BR42.3、BR43.1、BR43.2）。読み取りだけで、何も変えず、押さえを持たない。
 *
 * <p>結束指示（今日）は、社内の読み取りの門、暦の門の順に通る。ほかは社内の読み取りの門だけ。待ちきれなければ {@link
 * bouquet.shared.database.BusyException} を投げる（呼んだ側が lock-timeout にする）。
 */
@Service
class BundlingReader {
  private static final Logger LOG = LoggerFactory.getLogger(BundlingReader.class);

  /** 今日の作業に出す件数。 */
  private static final int NOTICE_LIMIT = 10;

  private static final Duration KEEP = Duration.ofSeconds(2);

  private final OrderStore orders;
  private final StockPlanning planning;
  private final Transactions transactions;
  private final StaffReadGate staffGate;
  private final CalendarGate calendarGate;
  private final BusinessCalendar calendar;
  private final SingleFlight<ShipmentSummary> summaries = new SingleFlight<>(KEEP);

  BundlingReader(
      OrderStore orders,
      StockPlanning planning,
      Transactions transactions,
      StaffReadGate staffGate,
      CalendarGate calendarGate,
      BusinessCalendar calendar) {
    this.orders = orders;
    this.planning = planning;
    this.transactions = transactions;
    this.staffGate = staffGate;
    this.calendarGate = calendarGate;
    this.calendar = calendar;
  }

  BundlingInstruction instruction(LocalDate shipDate) {
    var started = System.nanoTime();
    var today = calendar.today();
    BundlingInstruction result;
    if (shipDate.equals(today)) {
      result =
          staffGate.run(() ->
              calendarGate.run(() ->
                  transactions.readWithin(
                      CalendarService.STATEMENT_LIMIT, () -> readToday(shipDate))));
    } else {
      result =
          staffGate.run(() ->
              transactions.readWithin(
                  CalendarService.STATEMENT_LIMIT, () -> readOtherDay(shipDate, today)));
    }
    LOG.atInfo()
        .addKeyValue("event", "order.bundling-instruction-read")
        .addKeyValue("today", result.today())
        .addKeyValue("orderCount", result.sufficient().size() + result.insufficient().size())
        .addKeyValue("millis", Duration.ofNanos(System.nanoTime() - started).toMillis())
        .log("結束指示を読みました。");
    return result;
  }

  private BundlingInstruction readToday(LocalDate shipDate) {
    var accepted = orders.listByShipDate(OrderStates.ACCEPTED, shipDate);
    var allocation = planning.planLotAllocation(Bundling.needsOf(accepted));
    var sufficient = new java.util.ArrayList<Row>();
    var insufficient = new java.util.ArrayList<Row>();
    for (var order : accepted) {
      var shortfall = allocation.shortfallOf(order.orderNumber());
      if (shortfall.isPresent()) {
        insufficient.add(row(order, shortfall.get().shortItems()));
      } else {
        sufficient.add(row(order, List.of()));
      }
    }
    var instructionOrders = instructionOrders(accepted);
    return new BundlingInstruction(
        shipDate,
        true,
        BundlingInstructionRules.byProduct(instructionOrders),
        BundlingInstructionRules.itemTotals(instructionOrders),
        List.copyOf(sufficient),
        List.copyOf(insufficient),
        lotUses(allocation, sufficient),
        List.of());
  }

  private BundlingInstruction readOtherDay(LocalDate shipDate, LocalDate today) {
    var accepted = orders.listByShipDate(OrderStates.ACCEPTED, shipDate);
    var instructionOrders = instructionOrders(accepted);
    var rows = accepted.stream().map(order -> row(order, List.<ShortItem>of())).toList();
    return new BundlingInstruction(
        shipDate,
        false,
        BundlingInstructionRules.byProduct(instructionOrders),
        BundlingInstructionRules.itemTotals(instructionOrders),
        rows,
        List.of(),
        List.of(),
        shipDate.isBefore(today) ? rows : List.of());
  }

  private static List<LotUse> lotUses(LotAllocation allocation, List<Row> sufficient) {
    var numbers = sufficient.stream().map(Row::orderNumber).collect(Collectors.toSet());
    var totals = new LinkedHashMap<String, LotUse>();
    for (var allocated : allocation.allocated()) {
      if (!numbers.contains(allocated.orderNumber())) {
        continue;
      }
      for (var piece : allocated.pieces()) {
        totals.merge(
            piece.lotId(),
            new LotUse(piece.itemCode(), piece.lotId(), piece.arrivalDate(), piece.quantity()),
            (a, b) ->
                new LotUse(a.itemCode(), a.lotId(), a.arrivalDate(), a.quantity() + b.quantity()));
      }
    }
    return totals.values().stream()
        .sorted(
            Comparator.comparing(LotUse::itemCode)
                .thenComparing(LotUse::arrivalDate)
                .thenComparing(LotUse::lotId))
        .toList();
  }

  private static Row row(Order order, List<ShortItem> shortItems) {
    return new Row(
        order.orderNumber(),
        order.productCode(),
        order.productName(),
        order.version(),
        order.status(),
        shortItems);
  }

  private static List<InstructionOrder> instructionOrders(List<Order> accepted) {
    return accepted.stream()
        .map(order ->
            new InstructionOrder(
                order.orderNumber(),
                order.productCode(),
                order.productName(),
                order.materials().stream()
                    .map(m -> new InstructionLine(m.itemCode(), m.quantity()))
                    .toList()))
        .toList();
  }

  /** 出荷日が shipDate の結束済みの受注（出荷の区切り）。届け先つき。 */
  List<Order> bundledOn(LocalDate shipDate) {
    return staffGate.run(() ->
        transactions.readWithin(
            CalendarService.STATEMENT_LIMIT,
            () -> orders.listByShipDate(OrderStates.BUNDLED, shipDate)));
  }

  /** 出荷できずの月ごとの件数。0 件の月も含め、新しい月を先に。 */
  List<MonthCount> couldNotShipByMonth(YearMonth from, YearMonth to) {
    var counts =
        staffGate.run(() ->
            transactions.readWithin(
                CalendarService.STATEMENT_LIMIT,
                () ->
                    orders.couldNotShipByMonth(
                        MonthlyCounts.firstDay(from), MonthlyCounts.nextMonthFirstDay(to))));
    LOG.atInfo()
        .addKeyValue("event", "order.could-not-ship-counted")
        .addKeyValue("months", counts.size())
        .log("出荷できずの月ごとの件数を読みました。");
    return MonthlyCounts.fill(from, to, counts);
  }

  /** 出荷できずにした日が、その月の受注。 */
  List<Order> couldNotShipOf(YearMonth month) {
    return staffGate.run(() ->
        transactions.readWithin(
            CalendarService.STATEMENT_LIMIT,
            () ->
                orders.listCouldNotShip(
                    MonthlyCounts.firstDay(month), MonthlyCounts.nextMonthFirstDay(month))));
  }

  /** 今日の作業の材料。2 つの登録が同時に呼んでも、読み取りは 1 回で、2 秒の結果を共有する。 */
  ShipmentSummary shipmentSummary() {
    return summaries.get(() ->
        staffGate.run(() ->
            transactions.readWithin(
                CalendarService.STATEMENT_LIMIT,
                () -> {
                  var today = calendar.today();
                  var found =
                      orders.listUnrecorded(today, NOTICE_LIMIT).stream()
                          .map(order ->
                              new UnrecordedShipment(
                                  order.orderNumber(), order.shipDate(), order.status()))
                          .toList();
                  return new ShipmentSummary(
                      orders.countUnrecorded(today), found, orders.countOpenOn(today));
                })));
  }
}
