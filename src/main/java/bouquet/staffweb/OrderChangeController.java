package bouquet.staffweb;

import bouquet.accounts.CustomerAccounts;
import bouquet.accounts.CustomerName;
import bouquet.accounts.StaffIdentity;
import bouquet.ordering.Order;
import bouquet.ordering.Ordering;
import bouquet.ordering.calculation.OrderStates;
import bouquet.shared.JapaneseText;
import bouquet.shared.Refusal;
import bouquet.staffweb.Confirmation.Execution;
import jakarta.servlet.http.HttpServletRequest;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/**
 * 届け日の変更の確定と、注文の取り消し（S6、BR36.4、BR38.1、BR38.2）。社内の担当者なら、だれでも使える。
 *
 * <p>確定は、確かめの画面（受注の画面の確かめの結果）から送る。送るのは新しい日と、確かめたときの版だけ。担当者は、ログインの状態から決まる。 変更も取り消しも、できたら受注の画面へ 303
 * で進め、読み直しても同じ操作を送らない。
 */
@Controller
class OrderChangeController {
  private static final String ONE = OrderNotices.ORDERS + "/{orderNumber}";
  private static final String BUSY = "ただいま混み合っているため、できませんでした。しばらくしてから、もう一度お試しください。";

  private final Ordering ordering;
  private final CustomerAccounts customers;

  OrderChangeController(Ordering ordering, CustomerAccounts customers) {
    this.ordering = ordering;
    this.customers = customers;
  }

  private static String detail(String orderNumber) {
    return OrderNotices.ORDERS + "/" + BasicInfoPages.encode(orderNumber);
  }

  // ---- 届け日の変更 ----

  @Screen
  @PostMapping(ONE + "/delivery")
  ModelAndView change(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @PathVariable String orderNumber,
      @RequestParam(defaultValue = "") String newDate,
      @RequestParam(defaultValue = "") String version,
      HttpServletRequest request) {
    var readVersion = BasicInfoPages.readVersion(version);
    var parsed = parse(newDate);
    var heading = "受注 %s の届け日を変更できません".formatted(orderNumber);
    var back = detail(orderNumber);
    if (parsed == null) {
      RequestFacts.refuse(request, Refusal.INVALID_INPUT);
      return Confirmation.refuse(heading, List.of(), "新しい届け日は、2026-04-14 の形で入れてください。", back)
          .show(422);
    }
    var result = ordering.changeDeliveryDate(identity.actor(), orderNumber, parsed, readVersion);
    if (result.isDone()) {
      return Pages.redirect(back + "?changed=true");
    }
    var refusal = result.refusal();
    RequestFacts.refuse(request, refusal.reason());
    var checkBack = back + "?newDate=" + parsed;
    return switch (refusal.reason()) {
      case Refusal.NOT_FOUND -> throw new FailureException(Failure.ORDER_NOT_FOUND);
      case Refusal.CHANGED_BY_OTHER -> changedByOther(orderNumber, refusal, back);
      case Ordering.TRANSITION_NOT_ALLOWED ->
          Confirmation.refuse(
                  heading,
                  List.of(),
                  "この受注は「%s」のため、届け日を変えられません。"
                      .formatted(OrderStates.labelOf(String.valueOf(refusal.details()))),
                  back)
              .show(422);
      case "out-of-range" ->
          Confirmation.refuse(heading, List.of(), String.valueOf(refusal.details()), back)
              .show(422);
      case Refusal.INVALID_INPUT ->
          Confirmation.refuse(heading, List.of(), String.valueOf(refusal.details()), back)
              .show(422);
      case Ordering.MATERIALS_NOT_AVAILABLE ->
          Confirmation.refuse(
                  heading, List.of(), "確かめた後に材料が足りなくなり、変更できませんでした。もう一度確かめてください。", checkBack)
              .show(422);
      case "lock-timeout" -> Confirmation.refuse(heading, List.of(), BUSY, back).show(503);
      default -> throw new IllegalStateException("思いがけない断りです: " + refusal.reason());
    };
  }

  // ---- 取り消し ----

  @Screen
  @GetMapping(ONE + "/cancel")
  ModelAndView confirmCancel(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @PathVariable String orderNumber) {
    var found = ordering.getOrder(identity.actor(), orderNumber);
    if (!found.isDone()) {
      throw new FailureException(Failure.ORDER_NOT_FOUND);
    }
    var order = found.value();
    var heading = "受注 %s を取り消しますか".formatted(order.orderNumber());
    var back = detail(orderNumber);
    if (!order.status().equals(OrderStates.ACCEPTED)) {
      var reason =
          order.status().equals(OrderStates.BUNDLED)
              ? "結束済みのため取り消せません。"
              : "この受注は「%s」のため、取り消せません。".formatted(OrderStates.labelOf(order.status()));
      return Confirmation.refuse(heading, factsOf(order), reason, back).show(422);
    }
    return Confirmation.ask(
            heading,
            factsOf(order),
            new Execution(back + "/cancel", "この注文を取り消す", order.version()),
            back)
        .show(200);
  }

  @Screen
  @PostMapping(ONE + "/cancel")
  ModelAndView cancel(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @PathVariable String orderNumber,
      @RequestParam(defaultValue = "") String version,
      HttpServletRequest request) {
    var readVersion = BasicInfoPages.readVersion(version);
    var result = ordering.cancelOrder(identity.actor(), orderNumber, readVersion);
    var back = detail(orderNumber);
    if (result.isDone()) {
      return Pages.redirect(back + "?cancelled=true");
    }
    var refusal = result.refusal();
    RequestFacts.refuse(request, refusal.reason());
    var heading = "受注 %s を取り消せません".formatted(orderNumber);
    return switch (refusal.reason()) {
      case Refusal.NOT_FOUND -> throw new FailureException(Failure.ORDER_NOT_FOUND);
      case Refusal.CHANGED_BY_OTHER -> changedByOther(orderNumber, refusal, back);
      case Ordering.TRANSITION_NOT_ALLOWED ->
          Confirmation.refuse(
                  heading,
                  List.of(),
                  "この受注は「%s」のため、取り消せません。"
                      .formatted(OrderStates.labelOf(String.valueOf(refusal.details()))),
                  back)
              .show(422);
      case "lock-timeout" -> Confirmation.refuse(heading, List.of(), BUSY, back).show(503);
      default -> throw new IllegalStateException("思いがけない断りです: " + refusal.reason());
    };
  }

  // ---- 共通 ----

  private List<String> factsOf(Order order) {
    var name =
        customers.getCustomerNames(List.of(order.customerId())).stream()
            .findFirst()
            .map(OrderChangeController::nameOf)
            .orElse("（不明）");
    return List.of(
        "注文番号: " + order.orderNumber(),
        "得意先: " + name,
        "お届け日: " + JapaneseText.date(order.deliveryDate()),
        "取り消すと、使用予定が外れ、材料は余りに戻ります。理由は残りません。得意先へは、人が電話で伝えてください。");
  }

  private static String nameOf(CustomerName name) {
    // 消去済みかどうかは、消去の印で決める。欄が空かどうかでは決めない（BR51.1）。
    return name.isAnonymized() || name.name() == null ? PrivacyMessages.ERASED_SHORT : name.name();
  }

  private ModelAndView changedByOther(String orderNumber, Refusal refusal, String back) {
    var order = ((bouquet.shared.Conflict) refusal.details()).currentValue();
    var facts =
        order instanceof Order current
            ? List.of(
                "今の状態: " + OrderStates.labelOf(current.status()),
                "今の届け日: " + JapaneseText.date(current.deliveryDate()))
            : List.<String>of();
    return Confirmation.refuse(
            "受注 %s は、先に変わっています".formatted(orderNumber), facts, "先に変わっています。最新の状態を確かめてください。", back)
        .show(409);
  }

  /** 実在する日付だけを読む。範囲の確かめは、業務の部品が行う。 */
  private static @Nullable LocalDate parse(String value) {
    try {
      return LocalDate.parse(value.strip());
    } catch (DateTimeException e) {
      return null;
    }
  }
}
