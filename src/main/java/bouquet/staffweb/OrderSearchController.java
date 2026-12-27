package bouquet.staffweb;

import bouquet.accounts.CustomerAccounts;
import bouquet.accounts.CustomerName;
import bouquet.accounts.StaffIdentity;
import bouquet.ordering.Order;
import bouquet.ordering.OrderCriteria;
import bouquet.ordering.Ordering;
import bouquet.ordering.calculation.OrderStates;
import bouquet.shared.JapaneseText;
import bouquet.shared.Refusal;
import bouquet.shared.database.BusyException;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/**
 * 受注の検索と表示（S6、US6.1 の AC6.1.1）。社内の担当者なら、だれでも使える。
 *
 * <p>検索の語は、記録に出さない。変更と取り消しのボタンは、U6 が足す。
 */
@Controller
class OrderSearchController {
  static final String PATH = OrderNotices.ORDERS;

  private final Ordering ordering;
  private final CustomerAccounts customers;
  private final OrderChangeView changes;

  OrderSearchController(Ordering ordering, CustomerAccounts customers, OrderChangeView changes) {
    this.ordering = ordering;
    this.customers = customers;
    this.changes = changes;
  }

  /** 検索の条件の文字。日付として読めない値も、直せるようにそのまま残す。 */
  public record Form(
      String q,
      String deliveryFrom,
      String deliveryTo,
      String shipFrom,
      String shipTo,
      List<String> status) {}

  /** 一覧の 1 行。 */
  public record Row(
      String orderNumber,
      String customerName,
      String productName,
      String deliveryDate,
      String shipDate,
      String statusLabel) {}

  @Screen
  @GetMapping(PATH)
  ModelAndView search(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @RequestParam(defaultValue = "") String q,
      @RequestParam(defaultValue = "") String deliveryFrom,
      @RequestParam(defaultValue = "") String deliveryTo,
      @RequestParam(defaultValue = "") String shipFrom,
      @RequestParam(defaultValue = "") String shipTo,
      @RequestParam(defaultValue = "") List<String> status,
      @RequestParam(defaultValue = "1") int page) {
    var form = new Form(q.strip(), deliveryFrom, deliveryTo, shipFrom, shipTo, status);
    var model = new HashMap<String, Object>();
    model.put("form", form);
    model.put("states", states());
    model.put("rows", List.<Row>of());
    model.put("total", 0);
    model.put("page", 1);
    model.put("hasPrevious", false);
    model.put("hasNext", false);
    model.put("message", null);
    var problems = new java.util.ArrayList<String>();
    var criteria =
        new OrderCriteria(
            form.q().isEmpty() ? null : form.q(),
            date(deliveryFrom, "届け日の始め", problems),
            date(deliveryTo, "届け日の終わり", problems),
            date(shipFrom, "出荷日の始め", problems),
            date(shipTo, "出荷日の終わり", problems),
            null,
            null,
            status.stream().filter(OrderStates::isKnown).toList(),
            null);
    if (!problems.isEmpty()) {
      model.put("message", String.join(" ", problems));
      return Pages.show("orders/orders", 422, model);
    }
    try {
      var found = ordering.searchOrders(identity.actor(), criteria, page);
      var names =
          customers
              .getCustomerNames(found.items().stream().map(Order::customerId).distinct().toList())
              .stream()
              .collect(Collectors.toMap(CustomerName::customerId, Function.identity()));
      model.put(
          "rows",
          found.items().stream()
              .map(order ->
                  new Row(
                      order.orderNumber(),
                      nameOf(names.get(order.customerId())),
                      order.productName(),
                      JapaneseText.date(order.deliveryDate()),
                      JapaneseText.date(order.shipDate()),
                      OrderStates.labelOf(order.status())))
              .toList());
      var current = found.offset() / found.limit() + 1;
      var last = Math.max(1, (found.total() + found.limit() - 1) / found.limit());
      model.put("total", found.total());
      model.put("page", current);
      model.put("hasPrevious", current > 1);
      model.put("hasNext", current < last);
    } catch (BusyException e) {
      model.put("message", "ただいま混み合っているため、探せませんでした。しばらくしてから、もう一度お試しください。");
      return Pages.show("orders/orders", 503, model);
    } catch (RuntimeException e) {
      if (isTimeout(e)) {
        model.put("message", "時間内に探しきれませんでした。条件を絞って、もう一度お試しください。");
        return Pages.show("orders/orders", 503, model);
      }
      throw e;
    }
    return Pages.show("orders/orders", model);
  }

  @Screen
  @GetMapping(PATH + "/{orderNumber}")
  ModelAndView show(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @PathVariable String orderNumber,
      @RequestParam(required = false) @Nullable String newDate,
      @RequestParam(defaultValue = "") String changed,
      @RequestParam(defaultValue = "") String cancelled) {
    var result = ordering.getOrder(identity.actor(), orderNumber);
    if (!result.isDone()) {
      throw new FailureException(
          result.refusal().reason().equals(Refusal.NOT_FOUND)
              ? Failure.ORDER_NOT_FOUND
              : Failure.NOT_FOUND);
    }
    var order = result.value();
    var name =
        customers.getCustomerNames(List.of(order.customerId())).stream()
            .findFirst()
            .map(OrderSearchController::nameOf)
            .orElse("（不明）");
    var model = new HashMap<String, Object>();
    model.put("order", order);
    model.put("customerName", name);
    model.put("price", JapaneseText.money(order.price()));
    model.put("deliveryLabel", JapaneseText.date(order.deliveryDate()));
    model.put("shipLabel", JapaneseText.date(order.shipDate()));
    model.put("statusLabel", OrderStates.labelOf(order.status()));
    model.put("orderedAt", JapaneseText.dateTime(order.orderedAt()));
    model.put("isAnonymized", order.anonymizedAt() != null);
    var status = changes.addTo(model, identity.actor(), order, newDate);
    model.put("notice", noticeOf(order, changed.equals("true"), cancelled.equals("true")));
    return Pages.show("orders/order", status, model);
  }

  /** 変更か取り消しの後の知らせ。実際の状態と合うときだけ出す。 */
  private static @Nullable String noticeOf(Order order, boolean changed, boolean cancelled) {
    if (changed && order.status().equals(OrderStates.ACCEPTED)) {
      var date = order.deliveryDate();
      return "受注 %s の届け日を %d月%d日に変更しました。"
          .formatted(order.orderNumber(), date.getMonthValue(), date.getDayOfMonth());
    }
    if (cancelled && order.status().equals(OrderStates.CANCELLED)) {
      return "受注 %s を取り消しました。".formatted(order.orderNumber());
    }
    return null;
  }

  private static List<Map<String, String>> states() {
    return OrderStates.ALL.stream()
        .map(state -> Map.of("value", state, "label", OrderStates.labelOf(state)))
        .toList();
  }

  private static String nameOf(@Nullable CustomerName name) {
    if (name == null) {
      return "（不明）";
    }
    // 消去済みかどうかは、消去の印で決める。欄が空かどうかでは決めない（BR51.1）。
    return name.isAnonymized() || name.name() == null ? PrivacyMessages.ERASED_SHORT : name.name();
  }

  private static @Nullable LocalDate date(String value, String label, List<String> problems) {
    if (value.isBlank()) {
      return null;
    }
    try {
      return LocalDate.parse(value.strip());
    } catch (DateTimeException e) {
      problems.add(label + "は、2026-04-03 の形で入れてください。");
      return null;
    }
  }

  private static boolean isTimeout(Throwable failure) {
    for (var cause = failure; cause != null; cause = cause.getCause()) {
      if (cause instanceof java.sql.SQLException sql && "57014".equals(sql.getSQLState())) {
        return true;
      }
    }
    return false;
  }
}
