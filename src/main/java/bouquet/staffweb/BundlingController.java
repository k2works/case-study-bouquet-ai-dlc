package bouquet.staffweb;

import bouquet.accounts.StaffIdentity;
import bouquet.ordering.BundlingTarget;
import bouquet.ordering.Order;
import bouquet.ordering.Ordering;
import bouquet.ordering.calculation.BundlingRules;
import bouquet.ordering.calculation.OrderStates;
import bouquet.shared.BusinessCalendar;
import bouquet.shared.JapaneseText;
import bouquet.shared.Refusal;
import bouquet.staffweb.Confirmation.Execution;
import bouquet.stockplanning.StockPlanning;
import bouquet.stockplanning.calculation.OrderShortfall;
import jakarta.servlet.http.HttpServletRequest;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/**
 * 結束と出荷の画面（S7。US7.1 から US7.4）。社内の担当者なら、だれでも使える。
 *
 * <p>結束の確定は、確かめの画面を通る。成功は 303 で S7 に戻り（読み直しても同じ操作を送らない）、失敗は理由を示して、選んだ内容を残す。
 * 氏名、住所、電話番号、メッセージは、出荷の画面だけに出し、キャッシュを残さない。
 */
@Controller
class BundlingController {
  static final String PATH = "/bundling";
  private static final String SHIPPING = PATH + "/shipping";
  private static final String COUNTS = PATH + "/could-not-ship-counts";
  private static final String COULD_NOT_SHIP = PATH + "/could-not-ship/{orderNumber}";
  private static final String BUSY = "混み合っています。もう一度お試しください。";

  private final Ordering ordering;
  private final BusinessCalendar calendar;

  BundlingController(Ordering ordering, BusinessCalendar calendar) {
    this.ordering = ordering;
    this.calendar = calendar;
  }

  /** 選んだ出荷日。読めない値は、今日として扱う。 */
  private LocalDate dayOf(String text) {
    var parsed = parseDate(text);
    return parsed == null ? calendar.today() : parsed;
  }

  private static @Nullable LocalDate parseDate(String value) {
    try {
      return LocalDate.parse(value.strip());
    } catch (DateTimeException e) {
      return null;
    }
  }

  private static String location(String path, LocalDate shipDate) {
    return path + "?shipDate=" + shipDate;
  }

  // ---- 結束指示 ----

  @Screen
  @GetMapping(PATH)
  ModelAndView instruction(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @RequestParam(defaultValue = "") String shipDate,
      @RequestParam(required = false) @Nullable Integer bundledCount,
      @RequestParam(required = false) @Nullable String couldNotShipped) {
    var day = dayOf(shipDate);
    var model = new HashMap<String, Object>();
    model.put("shipDate", day.toString());
    model.put("shipLabel", JapaneseText.date(day));
    model.put("maxTargets", BundlingRules.MAX_TARGETS);
    model.put("message", null);
    model.put("notice", noticeOf(bundledCount, couldNotShipped));
    model.put("canBundle", false);
    var result = ordering.getBundlingInstruction(identity.actor(), day);
    if (!result.isDone()) {
      model.put("message", result.refusal().reason().equals("lock-timeout") ? BUSY : "読み込めませんでした。");
      model.put("instruction", null);
      return noStore(Pages.show("bundling/instruction", 503, model));
    }
    var instruction = result.value();
    model.put("instruction", instruction);
    model.put("canBundle", instruction.today() && !instruction.sufficient().isEmpty());
    return noStore(Pages.show("bundling/instruction", model));
  }

  private static @Nullable String noticeOf(@Nullable Integer bundled, @Nullable String cns) {
    if (bundled != null) {
      return "%d 件を結束済みにしました。".formatted(bundled);
    }
    if ("true".equals(cns)) {
      return "出荷できずにしました。得意先への連絡が必要です。";
    }
    return null;
  }

  // ---- 結束の確定 ----

  @Screen
  @PostMapping(PATH + "/bundle")
  ModelAndView bundle(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @RequestParam(defaultValue = "") String shipDate,
      @RequestParam(name = "target", defaultValue = "") List<String> targetTexts,
      @RequestParam(defaultValue = "") String confirmed,
      HttpServletRequest request) {
    var day = dayOf(shipDate);
    var back = location(PATH, day);
    var targets = parseTargets(targetTexts);
    var checked =
        targets == null
            ? "選んだ受注の形が正しくありません。"
            : BundlingRules.checkTargets(
                targets.stream().map(BundlingTarget::orderNumber).toList());
    if (checked != null) {
      RequestFacts.refuse(request, Refusal.INVALID_INPUT);
      return Confirmation.refuse("結束できません", List.of(), checked, back).show(422);
    }
    if (!"true".equals(confirmed)) {
      var facts = new ArrayList<String>();
      facts.add("結束する受注: %d 件".formatted(targets.size()));
      targets.forEach(target -> facts.add("注文番号: " + target.orderNumber()));
      facts.add("結束すると、使う入荷分の本数が減り、使用予定が外れます。");
      return Pages.show(
          "bundling/bundle-confirm",
          Map.of(
              "shipDate", day.toString(),
              "facts", facts,
              "targets", targetTexts,
              "back", back));
    }
    var result = ordering.bundleOrders(identity.actor(), targets);
    if (result.isDone()) {
      return Pages.redirect(location(PATH, day) + "&bundledCount=" + result.value().size());
    }
    var refusal = result.refusal();
    RequestFacts.refuse(request, refusal.reason());
    return refusedBundle(refusal, back);
  }

  private ModelAndView refusedBundle(Refusal refusal, String back) {
    var heading = "結束できませんでした";
    return switch (refusal.reason()) {
      case StockPlanning.MATERIALS_NOT_AVAILABLE -> shortage(refusal, back);
      case Refusal.CHANGED_BY_OTHER ->
          Confirmation.refuse(heading, List.of(), "先に変わっています。指示を読み直して、もう一度お試しください。", back)
              .show(409);
      case "date-passed" ->
          Confirmation.refuse(
                  heading,
                  List.of(),
                  "出荷日を過ぎたため、結束済みにできません。出荷できずにする、届け日を変える、取り消すのどれかを選んでください。",
                  back)
              .show(422);
      case "not-yet" ->
          Confirmation.refuse(heading, List.of(), "出荷日の当日だけ結束済みにできます。", back).show(422);
      case Ordering.TRANSITION_NOT_ALLOWED ->
          Confirmation.refuse(
                  heading,
                  List.of(),
                  "この受注は「%s」のため、結束済みにできません。"
                      .formatted(OrderStates.labelOf(String.valueOf(refusal.details()))),
                  back)
              .show(422);
      case Refusal.NOT_FOUND ->
          Confirmation.refuse(heading, List.of(), "受注が見つかりません。", back).show(404);
      case Refusal.INVALID_INPUT ->
          Confirmation.refuse(heading, List.of(), String.valueOf(refusal.details()), back)
              .show(422);
      case "lock-timeout" -> Confirmation.refuse(heading, List.of(), BUSY, back).show(503);
      default -> throw new IllegalStateException("思いがけない断りです: " + refusal.reason());
    };
  }

  private ModelAndView shortage(Refusal refusal, String back) {
    var facts = new ArrayList<String>();
    var items = new ArrayList<String>();
    if (refusal.details() instanceof List<?> list) {
      for (var one : list) {
        var shortfall = (OrderShortfall) one;
        shortfall
            .shortItems()
            .forEach(item -> {
              facts.add(
                  "%s: %s が %d 本足りません"
                      .formatted(shortfall.orderNumber(), item.itemCode(), item.quantity()));
              if (!items.contains(item.itemCode())) {
                items.add(item.itemCode());
              }
            });
      }
    }
    return Pages.show(
        "bundling/bundle-refused",
        422,
        Map.of(
            "heading", "材料が足りず、結束できませんでした",
            "facts", facts,
            "items", items,
            "back", back));
  }

  private static @Nullable List<BundlingTarget> parseTargets(List<String> texts) {
    var targets = new ArrayList<BundlingTarget>();
    for (var text : texts) {
      var colon = text.indexOf(':');
      if (colon <= 0) {
        return null;
      }
      var version = BasicInfoPages.readVersion(text.substring(colon + 1));
      targets.add(new BundlingTarget(text.substring(0, colon), version));
    }
    return targets;
  }

  // ---- 出荷 ----

  @Screen
  @GetMapping(SHIPPING)
  ModelAndView shipping(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @RequestParam(defaultValue = "") String shipDate,
      @RequestParam(required = false) @Nullable Integer shippedCount) {
    var day = dayOf(shipDate);
    var model = new HashMap<String, Object>();
    model.put("shipDate", day.toString());
    model.put("shipLabel", JapaneseText.date(day));
    model.put("notice", shippedCount == null ? null : "%d 件を出荷済みにしました。".formatted(shippedCount));
    model.put("message", null);
    var result = ordering.listBundledOrders(identity.actor(), day);
    if (!result.isDone()) {
      model.put("message", BUSY);
      model.put("orders", List.of());
      return noStore(Pages.show("bundling/shipping", 503, model));
    }
    model.put("orders", result.value());
    return noStore(Pages.show("bundling/shipping", model));
  }

  @Screen
  @PostMapping(PATH + "/ship")
  ModelAndView ship(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @RequestParam(defaultValue = "") String shipDate,
      @RequestParam(name = "target", defaultValue = "") List<String> targetTexts,
      HttpServletRequest request) {
    var day = dayOf(shipDate);
    var back = location(SHIPPING, day);
    var targets = parseTargets(targetTexts);
    var heading = "出荷済みにできませんでした";
    if (targets == null || targets.isEmpty()) {
      RequestFacts.refuse(request, Refusal.INVALID_INPUT);
      return Confirmation.refuse(heading, List.of(), "出荷する受注を選んでください。", back).show(422);
    }
    var result = ordering.shipOrders(identity.actor(), targets);
    if (result.isDone()) {
      return Pages.redirect(back + "&shippedCount=" + result.value().size());
    }
    var refusal = result.refusal();
    RequestFacts.refuse(request, refusal.reason());
    return switch (refusal.reason()) {
      case Ordering.TRANSITION_NOT_ALLOWED ->
          Confirmation.refuse(heading, List.of(), "先に結束してください。", back).show(422);
      case Refusal.CHANGED_BY_OTHER ->
          Confirmation.refuse(heading, List.of(), "先に変わっています。読み直して、もう一度お試しください。", back).show(409);
      case Refusal.NOT_FOUND ->
          Confirmation.refuse(heading, List.of(), "受注が見つかりません。", back).show(404);
      case Refusal.INVALID_INPUT ->
          Confirmation.refuse(heading, List.of(), String.valueOf(refusal.details()), back)
              .show(422);
      case "lock-timeout" -> Confirmation.refuse(heading, List.of(), BUSY, back).show(503);
      default -> throw new IllegalStateException("思いがけない断りです: " + refusal.reason());
    };
  }

  // ---- 出荷できず ----

  @Screen
  @GetMapping(COULD_NOT_SHIP)
  ModelAndView confirmCouldNotShip(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @PathVariable String orderNumber) {
    var found = ordering.getOrder(identity.actor(), orderNumber);
    if (!found.isDone()) {
      throw new FailureException(Failure.ORDER_NOT_FOUND);
    }
    var order = found.value();
    var heading = "受注 %s を出荷できずにしますか".formatted(order.orderNumber());
    var back = PATH;
    var reason =
        BundlingRules.refusalOf(
            BundlingRules.couldNotShipOutcome(order.status(), calendar.today(), order.shipDate()));
    if (reason != null) {
      return Confirmation.refuse(heading, List.of(), couldNotShipReason(reason, order), back)
          .show(422);
    }
    return noStore(
        Confirmation.ask(
                heading,
                factsOf(order),
                new Execution(
                    PATH + "/could-not-ship/" + BasicInfoPages.encode(orderNumber),
                    "出荷できずにする",
                    order.version()),
                back)
            .show(200));
  }

  @Screen
  @PostMapping(COULD_NOT_SHIP)
  ModelAndView couldNotShip(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @PathVariable String orderNumber,
      @RequestParam(defaultValue = "") String version,
      HttpServletRequest request) {
    var result =
        ordering.markCouldNotShip(
            identity.actor(), orderNumber, BasicInfoPages.readVersion(version));
    if (result.isDone()) {
      return Pages.redirect(PATH + "?couldNotShipped=true");
    }
    var refusal = result.refusal();
    RequestFacts.refuse(request, refusal.reason());
    var heading = "受注 %s を出荷できずにできません".formatted(orderNumber);
    return switch (refusal.reason()) {
      case Refusal.NOT_FOUND -> throw new FailureException(Failure.ORDER_NOT_FOUND);
      case Refusal.CHANGED_BY_OTHER ->
          Confirmation.refuse(heading, List.of(), "先に変わっています。最新の状態を確かめてください。", PATH).show(409);
      case "not-yet" ->
          Confirmation.refuse(heading, List.of(), "出荷日が明日以降のため、出荷できずにできません。", PATH).show(422);
      case Ordering.TRANSITION_NOT_ALLOWED ->
          Confirmation.refuse(
                  heading,
                  List.of(),
                  "この受注は「%s」のため、出荷できずにできません。"
                      .formatted(OrderStates.labelOf(String.valueOf(refusal.details()))),
                  PATH)
              .show(422);
      case "lock-timeout" -> Confirmation.refuse(heading, List.of(), BUSY, PATH).show(503);
      default -> throw new IllegalStateException("思いがけない断りです: " + refusal.reason());
    };
  }

  private static String couldNotShipReason(String reason, Order order) {
    return switch (reason) {
      case "not-yet" -> "出荷日が明日以降のため、出荷できずにできません。";
      default -> "この受注は「%s」のため、出荷できずにできません。".formatted(OrderStates.labelOf(order.status()));
    };
  }

  private static List<String> factsOf(Order order) {
    return List.of(
        "注文番号: " + order.orderNumber(),
        "お届け先のお名前: " + order.recipientName(),
        "お届け先の住所: " + order.recipientAddress(),
        "出荷日: " + JapaneseText.date(order.shipDate()),
        "出荷できずにすると、使用予定が外れます。記録した後、得意先への連絡が必要です。");
  }

  // ---- 出荷できずの月ごとの件数 ----

  @Screen
  @GetMapping(COUNTS)
  ModelAndView counts(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @RequestParam(defaultValue = "") String fromMonth,
      @RequestParam(defaultValue = "") String toMonth) {
    var from = fromMonth.isEmpty() ? null : BundlingRules.parseMonth(fromMonth);
    var to = toMonth.isEmpty() ? null : BundlingRules.parseMonth(toMonth);
    var model = new HashMap<String, Object>();
    model.put("fromMonth", fromMonth);
    model.put("toMonth", toMonth);
    model.put("message", null);
    model.put("rows", List.of());
    if ((!fromMonth.isEmpty() && from == null) || (!toMonth.isEmpty() && to == null)) {
      model.put("message", "月は 2026-04 の形で入れてください。");
      return Pages.show("bundling/counts", 422, model);
    }
    var result = ordering.countCouldNotShipByMonth(identity.actor(), from, to);
    if (!result.isDone()) {
      var busy = result.refusal().reason().equals("lock-timeout");
      model.put("message", busy ? BUSY : String.valueOf(result.refusal().details()));
      return Pages.show("bundling/counts", busy ? 503 : 422, model);
    }
    model.put("rows", result.value());
    return Pages.show("bundling/counts", model);
  }

  @Screen
  @GetMapping(COUNTS + "/{month}")
  ModelAndView month(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity, @PathVariable String month) {
    var parsed = BundlingRules.parseMonth(month);
    if (parsed == null) {
      throw new FailureException(Failure.ORDER_NOT_FOUND);
    }
    var result = ordering.listCouldNotShipOfMonth(identity.actor(), parsed);
    var model = new HashMap<String, Object>();
    model.put("month", parsed.toString());
    model.put("message", result.isDone() ? null : BUSY);
    model.put("orders", result.isDone() ? result.value() : List.of());
    return Pages.show("bundling/month", result.isDone() ? 200 : 503, model);
  }

  /** 届け先を示す画面の印。キャッシュを残さない指示は、SecurityHeaders がすべての応答に付ける。 */
  private static ModelAndView noStore(ModelAndView view) {
    return view;
  }
}
