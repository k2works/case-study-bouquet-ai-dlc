package bouquet.staffweb;

import bouquet.accounts.StaffIdentity;
import bouquet.purchasing.ArrivalChange;
import bouquet.purchasing.NewReceipt;
import bouquet.purchasing.PurchaseOrder;
import bouquet.purchasing.Purchasing;
import bouquet.purchasing.StatusFilter;
import bouquet.purchasing.calculation.ArrivalDates;
import bouquet.purchasing.calculation.PurchaseLimits;
import bouquet.purchasing.calculation.ShortageQuery;
import bouquet.purchasing.calculation.SubmissionKeyForm;
import bouquet.shared.BusinessCalendar;
import bouquet.shared.FieldError;
import bouquet.shared.InputNormalizer;
import bouquet.shared.JapaneseText;
import bouquet.shared.Refusal;
import bouquet.staffweb.Confirmation.Execution;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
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

/** 入荷（S5、US4.4、US4.5）。入荷の記録と、入荷予定日の変更。記録した入荷は直せない（BR24.6）。 */
@Controller
class ReceiptController {
  static final String PATH = "/receipts";
  private static final String ONE = PurchaseController.PATH + "/{number}";
  private static final Map<String, String> FIELDS =
      Map.of("receivedDate", "date", "receivedQuantity", "quantity", "submissionKey", "key");
  private static final Map<String, String> LABELS =
      Map.of(
          "date", "入荷した日",
          "quantity", "入荷した本数",
          "key", "送信の番号",
          "purchaseNumber", "発注番号");

  private final Purchasing purchasing;
  private final BusinessCalendar calendar;
  private final PurchaseViews views;

  ReceiptController(Purchasing purchasing, BusinessCalendar calendar, PurchaseViews views) {
    this.purchasing = purchasing;
    this.calendar = calendar;
    this.views = views;
  }

  /** 入れた内容。画面に戻すため、読めなかった文字も残す。 */
  record Form(String date, String quantity, String key) {}

  // ---- 入荷待ちと未入荷の一覧 ----

  @Screen
  @GetMapping(PATH)
  ModelAndView list(
      @RequestParam(required = false) @Nullable String after,
      @RequestParam(required = false) @Nullable String saved,
      @RequestParam(required = false) @Nullable String number) {
    var orders = purchasing.list(StatusFilter.OPEN, after);
    var model = new HashMap<String, Object>();
    model.put("rows", views.rowsOf(orders.rows()));
    model.put("nextAfter", orders.nextAfter());
    model.put("today", calendar.today().toString());
    model.put("notice", savedNotice(saved, number));
    return Pages.show("staff/receipts", model);
  }

  private @Nullable String savedNotice(@Nullable String saved, @Nullable String number) {
    if (!"arrival".equals(saved) || number == null) {
      return null;
    }
    return purchasing
        .find(number)
        .filter(PurchaseOrder::isPending)
        .map(order ->
            "%s の入荷予定日を %s に変えました。仕入先へは人が連絡してください: %s（%s）"
                .formatted(
                    order.purchaseNumber(),
                    JapaneseText.date(order.expectedArrivalDate()),
                    order.supplierName(),
                    order.supplierContact()))
        .orElse(null);
  }

  // ---- 入荷の記録 ----

  @Screen
  @GetMapping(ONE + "/receive")
  ModelAndView receiveForm(@PathVariable String number) {
    var order = find(number);
    return receivePage(
        200,
        order,
        new Form(
            calendar.today().toString(),
            String.valueOf(order.orderedQuantity()),
            SubmissionKeyForm.generate()),
        FormErrors.NONE);
  }

  private ModelAndView receivePage(int status, PurchaseOrder order, Form form, FormErrors errors) {
    var model = new HashMap<String, Object>();
    model.put("order", order);
    model.put("row", views.rowsOf(List.of(order)).getFirst());
    model.put("form", form);
    model.put("errors", errors);
    model.put("today", calendar.today().toString());
    model.put("ordered", order.orderedDate().toString());
    return Pages.show("staff/receive-form", status, model);
  }

  private PurchaseOrder find(String number) {
    return purchasing
        .find(number)
        .orElseThrow(() -> new FailureException(Failure.PURCHASE_NOT_FOUND));
  }

  @PostMapping(ONE + "/receive")
  ModelAndView receive(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @PathVariable String number,
      @RequestParam(defaultValue = "") String date,
      @RequestParam(defaultValue = "") String quantity,
      @RequestParam(defaultValue = "") String version,
      @RequestParam(defaultValue = "") String key,
      @RequestParam(defaultValue = "") String confirmed,
      HttpServletRequest request) {
    var readVersion = BasicInfoPages.readVersion(version);
    var order = find(number);
    var form = new Form(date, quantity, key);
    var day = PurchaseViews.dateOf(date);
    var count = InputNormalizer.integer(quantity);
    var shape = shapeErrors(order, form, day, count);
    if (!shape.isEmpty()) {
      return receivePage(422, order, form, new FormErrors(shape, LABELS));
    }
    if (!"yes".equals(confirmed)
        && order.isPending()
        && day != null
        && purchasing.isExpiredOnArrival(order.itemCode(), day)) {
      return askAboutExpiry(order, day, count, key, readVersion);
    }
    var before = beforeShortages(order.itemCode());
    var result =
        purchasing.receive(identity.actor(), new NewReceipt(number, readVersion, day, count, key));
    if (result.isDone()) {
      var target = "%s/%s/received".formatted(PurchaseController.PATH, number);
      return Pages.redirect(
          before == null
              ? target
              : "%s?item=%s&gaps=%s"
                  .formatted(target, BasicInfoPages.encode(order.itemCode()), before));
    }
    var refusal = result.refusal();
    RequestFacts.refuse(request, refusal.reason());
    return switch (refusal.reason()) {
      case Purchasing.DUPLICATE_SUBMISSION ->
          Pages.redirect(PurchaseController.PATH + "/" + number + "/received");
      case Refusal.NOT_FOUND -> throw new FailureException(Failure.PURCHASE_NOT_FOUND);
      case Refusal.CHANGED_BY_OTHER -> PurchaseController.changed(refusal);
      case Refusal.INVALID_INPUT ->
          receivePage(
              422,
              order,
              form,
              new FormErrors(PurchaseViews.toFormFields(refusal.fieldErrors(), FIELDS), LABELS));
      case Purchasing.LOCK_TIMEOUT ->
          receivePage(
              503,
              order,
              form,
              new FormErrors(
                  List.of(new FieldError("purchaseNumber", PurchaseViews.BUSY)), LABELS));
      default -> throw new IllegalStateException("思いがけない断りです: " + refusal.reason());
    };
  }

  /** 入荷の前の不足。読めなければ運ばない（比べられません）。確定の答えは、後の不足の読み取りを待たない。 */
  private @Nullable String beforeShortages(String itemCode) {
    try {
      return ShortageQuery.encode(purchasing.shortagesOf(itemCode));
    } catch (RuntimeException e) {
      return null;
    }
  }

  private List<FieldError> shapeErrors(
      PurchaseOrder order, Form form, @Nullable LocalDate day, @Nullable Integer count) {
    var errors = new ArrayList<FieldError>();
    if (day == null) {
      errors.add(new FieldError("date", "入荷した日は 2026-04-01 のような形で入れてください。"));
    } else {
      ArrivalDates.checkReceived(day, order.orderedDate(), calendar.today())
          .forEach(problem -> errors.add(new FieldError("date", problem.message())));
    }
    ArrivalDates.checkReceivedQuantity(count)
        .forEach(problem -> errors.add(new FieldError("quantity", problem.message())));
    if (!SubmissionKeyForm.isValid(form.key())) {
      errors.add(new FieldError("key", "送信の番号が正しくありません。画面を開き直してください。"));
    }
    return errors;
  }

  private ModelAndView askAboutExpiry(
      PurchaseOrder order, LocalDate day, @Nullable Integer count, String key, int version) {
    var fields = new LinkedHashMap<String, String>();
    fields.put("date", day.toString());
    fields.put("quantity", String.valueOf(count));
    fields.put("key", key);
    fields.put("confirmed", "yes");
    return Confirmation.ask(
            "この入荷分は期限を過ぎています",
            List.of(
                "発注番号: " + order.purchaseNumber(),
                "入荷した日 %s の入荷分は、期限を過ぎています。".formatted(JapaneseText.date(day)),
                "記録すると、廃棄を記録する対象になり、入荷本数にも数えます。"),
            new Execution(
                PurchaseController.PATH + "/" + order.purchaseNumber() + "/receive",
                "期限を過ぎていても入荷を記録する",
                version,
                fields),
            PATH)
        .show(200);
  }

  // ---- 記録の後の画面 ----

  @Screen
  @GetMapping(ONE + "/received")
  ModelAndView received(
      @PathVariable String number,
      @RequestParam(required = false) @Nullable String item,
      @RequestParam(required = false) @Nullable String gaps,
      HttpServletRequest request) {
    var order = find(number);
    var model = new HashMap<String, Object>();
    model.put("order", order);
    model.put("row", views.rowsOf(List.of(order)).getFirst());
    var query = request.getQueryString();
    var comparison =
        purchasing.compare(order.itemCode(), item, gaps, query == null ? 0 : query.length());
    model.put("comparison", comparison);
    model.put(
        "difference",
        order.receivedQuantity() == null
            ? ""
            : bouquet.purchasing.calculation.Differences.receiptText(
                order.receivedQuantity(), order.orderedQuantity()));
    model.put(
        "isSame",
        order.receivedQuantity() != null && order.receivedQuantity() == order.orderedQuantity());
    model.put(
        "gaps",
        comparison.added().stream()
            .map(gap -> "%s に %d 本".formatted(JapaneseText.shortDate(gap.date()), gap.quantity()))
            .toList());
    model.put("maxQuantity", PurchaseLimits.MAX_QUANTITY);
    return Pages.show("staff/receive-result", model);
  }

  // ---- 入荷予定日の変更 ----

  @Screen
  @GetMapping(ONE + "/arrival")
  ModelAndView confirmArrival(
      @PathVariable String number, @RequestParam(defaultValue = "") String date) {
    var order = find(number);
    var name = views.namesOf(List.of(order.itemCode())).getOrDefault(order.itemCode(), "");
    var heading = "%s の入荷予定日を変えますか".formatted(order.purchaseNumber());
    var base = PurchaseController.factsOf(order, name);
    if (!order.isPending()) {
      return Confirmation.refuse(heading, base, "入荷済みか取り消し済みの発注は、入荷予定日を変えられません。", PATH).show(422);
    }
    var day = PurchaseViews.dateOf(date);
    var problem = views.arrivalProblem(order, day);
    if (problem != null || day == null) {
      return Confirmation.refuse(heading, base, problem, PATH).show(422);
    }
    var impact = purchasing.arrivalImpact(number, day).value();
    if (!impact.isAvailable()) {
      return Confirmation.retry(
              heading,
              base,
              "変えたときの影響を読み込めませんでした。",
              PurchaseController.PATH + "/" + number + "/arrival?date=" + day,
              PATH)
          .show(200);
    }
    var facts = new ArrayList<>(base);
    facts.add("新しい入荷予定日: " + JapaneseText.date(day));
    facts.add(
        impact.newShortages().isEmpty()
            ? "変えたために新しく生じる不足: ありません"
            : "変えたために新しく生じる不足: "
                + String.join(
                    "、",
                    impact.newShortages().stream()
                        .map(gap ->
                            "%s に %d 本"
                                .formatted(JapaneseText.shortDate(gap.date()), gap.quantity()))
                        .toList()));
    facts.add(
        impact.waste().isAvailable()
            ? "廃棄の見込みの増減: %+d 本".formatted(impact.waste().change())
            : "廃棄の見込み: 読み込めませんでした");
    facts.add("仕入先へは人が連絡してください: %s（%s）".formatted(order.supplierName(), order.supplierContact()));
    var fields = new LinkedHashMap<String, String>();
    fields.put("date", day.toString());
    return Confirmation.ask(
            heading,
            facts,
            new Execution(
                PurchaseController.PATH + "/" + number + "/arrival",
                "入荷予定日を変える",
                order.version(),
                fields),
            PATH)
        .show(200);
  }

  @PostMapping(ONE + "/arrival")
  ModelAndView changeArrival(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @PathVariable String number,
      @RequestParam(defaultValue = "") String date,
      @RequestParam(defaultValue = "") String version,
      HttpServletRequest request) {
    var readVersion = BasicInfoPages.readVersion(version);
    var order = find(number);
    var day = PurchaseViews.dateOf(date);
    var problem = order.isPending() ? views.arrivalProblem(order, day) : "入荷予定日を変えられない状態です。";
    var heading = "%s の入荷予定日を変えられません".formatted(number);
    if (problem != null) {
      RequestFacts.refuse(request, Refusal.INVALID_INPUT);
      return Confirmation.refuse(heading, List.of(), problem, PATH).show(422);
    }
    var result =
        purchasing.changeArrival(identity.actor(), new ArrivalChange(number, readVersion, day));
    if (result.isDone()) {
      return Pages.redirect(PATH + "?saved=arrival&number=" + BasicInfoPages.encode(number));
    }
    var refusal = result.refusal();
    RequestFacts.refuse(request, refusal.reason());
    return switch (refusal.reason()) {
      case Refusal.NOT_FOUND -> throw new FailureException(Failure.PURCHASE_NOT_FOUND);
      case Refusal.CHANGED_BY_OTHER -> PurchaseController.changed(refusal);
      case Refusal.INVALID_INPUT ->
          Confirmation.refuse(
                  heading, List.of(), PurchaseViews.firstMessage(refusal, "変えられません。"), PATH)
              .show(422);
      case Purchasing.LOCK_TIMEOUT ->
          Confirmation.refuse(heading, List.of(), PurchaseViews.BUSY, PATH).show(503);
      default -> throw new IllegalStateException("思いがけない断りです: " + refusal.reason());
    };
  }
}
