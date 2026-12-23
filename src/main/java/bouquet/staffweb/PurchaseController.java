package bouquet.staffweb;

import bouquet.accounts.StaffIdentity;
import bouquet.purchasing.NewPurchase;
import bouquet.purchasing.PurchaseDraft;
import bouquet.purchasing.PurchaseOrder;
import bouquet.purchasing.Purchasing;
import bouquet.purchasing.StatusFilter;
import bouquet.purchasing.calculation.SubmissionKeyForm;
import bouquet.shared.Conflict;
import bouquet.shared.FieldError;
import bouquet.shared.InputNormalizer;
import bouquet.shared.JapaneseText;
import bouquet.shared.Refusal;
import bouquet.staffweb.Confirmation.Execution;
import jakarta.servlet.http.HttpServletRequest;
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

/** 発注（S4、US4.1 から US4.3、US4.7）。記録、一覧、取り消し、余りと廃棄の見込み。仕入先へは送らない。 */
@Controller
class PurchaseController {
  static final String PATH = "/purchases";
  private static final String ONE = PATH + "/{number}";
  private static final Map<String, String> FIELDS =
      Map.of(
          "itemCode", "item",
          "requiredQuantity", "required",
          "orderedQuantity", "ordered",
          "expectedArrivalDate", "date",
          "submissionKey", "key");
  private static final Map<String, String> LABELS =
      Map.of(
          "item", "単品",
          "required", "必要な本数",
          "ordered", "発注する本数",
          "date", "入荷予定日",
          "key", "送信の番号",
          "purchaseNumber", "発注番号");

  private final Purchasing purchasing;
  private final PurchaseViews views;

  PurchaseController(Purchasing purchasing, PurchaseViews views) {
    this.purchasing = purchasing;
    this.views = views;
  }

  /** 入れた内容。画面に戻すため、読めなかった文字も残す。 */
  record Form(String item, String required, String ordered, String date, String key) {
    static Form empty() {
      return new Form("", "", "", "", SubmissionKeyForm.generate());
    }
  }

  // ---- 一覧と記録の画面 ----

  @Screen
  @GetMapping(PATH)
  ModelAndView open(
      @RequestParam(defaultValue = "all") String status,
      @RequestParam(required = false) @Nullable String after,
      @RequestParam(required = false) @Nullable String item,
      @RequestParam(required = false) @Nullable String required,
      @RequestParam(required = false) @Nullable String ordered,
      @RequestParam(required = false) @Nullable String date,
      @RequestParam(required = false) @Nullable String quantity,
      @RequestParam(required = false) @Nullable String saved,
      @RequestParam(required = false) @Nullable String number) {
    var form = Form.empty();
    String note = null;
    var tooLate = false;
    if (item != null && quantity != null && date != null) {
      var draft = draftOf(item, quantity, date);
      if (draft != null) {
        form =
            new Form(
                draft.item().itemCode(),
                String.valueOf(draft.requiredQuantity()),
                "",
                draft.expectedArrivalDate().toString(),
                form.key());
        tooLate = draft.isTooLate();
        note = draftNote(draft);
      }
    } else if (item != null) {
      form =
          new Form(
              InputNormalizer.code(item), text(required), text(ordered), text(date), form.key());
    }
    var model =
        page(form, FormErrors.NONE, StatusFilter.of(status).orElse(StatusFilter.ALL), after);
    model.put("notice", savedNotice(saved, number));
    model.put("draftNote", note);
    model.put("tooLate", tooLate);
    return Pages.show("staff/purchases", model);
  }

  private static String text(@Nullable String value) {
    return value == null ? "" : value;
  }

  private @Nullable PurchaseDraft draftOf(String item, String quantity, String date) {
    var count = InputNormalizer.integer(quantity);
    var day = PurchaseViews.dateOf(date);
    if (count == null || count < 1 || day == null) {
      return null;
    }
    var result = purchasing.draft(InputNormalizer.code(item), count, day);
    return result.isDone() ? result.value() : null;
  }

  private String draftNote(PurchaseDraft draft) {
    var parts = new ArrayList<String>();
    if (draft.isTooLate()) {
      parts.add(
          "発注しても、必要な日（%s）には間に合いません。入荷予定日に最短の日（%s）を入れました。"
              .formatted(
                  JapaneseText.shortDate(draft.neededDate()),
                  JapaneseText.shortDate(draft.expectedArrivalDate())));
    }
    if (draft.isCapped()) {
      parts.add("必要な本数が上限を超えるため、入れられる最大の %d 本にしました。".formatted(draft.requiredQuantity()));
    }
    return parts.isEmpty() ? "" : String.join(" ", parts);
  }

  private @Nullable String savedNotice(@Nullable String saved, @Nullable String number) {
    if (!"cancelled".equals(saved) || number == null) {
      return null;
    }
    return purchasing
        .find(number)
        .filter(order -> order.status().equals("cancelled"))
        .map(order -> "%s の発注を取り消しました。仕入先へは人が連絡してください。".formatted(order.purchaseNumber()))
        .orElse(null);
  }

  private Map<String, Object> page(
      Form form, FormErrors errors, StatusFilter filter, @Nullable String after) {
    var orders = purchasing.list(filter, after);
    var model = new HashMap<String, Object>();
    model.put("form", form);
    model.put("errors", errors);
    model.put("filter", filter);
    model.put(
        "filters",
        List.of(
            StatusFilter.ALL,
            StatusFilter.PENDING,
            StatusFilter.OVERDUE,
            StatusFilter.RECEIVED,
            StatusFilter.CANCELLED));
    model.put("rows", views.rowsOf(orders.rows()));
    model.put("nextAfter", orders.nextAfter());
    model.put("items", purchasing.activeItems());
    model.put("openOrders", openOrdersOf(form.item()));
    model.put("preview", previewOf(form));
    model.put("notice", null);
    model.put("draftNote", null);
    model.put("tooLate", false);
    return model;
  }

  private List<PurchaseViews.Row> openOrdersOf(String item) {
    return item.isBlank()
        ? List.of()
        : views.rowsOf(purchasing.openOrdersOf(InputNormalizer.code(item)));
  }

  private @Nullable Map<String, Object> previewOf(Form form) {
    if (form.item().isBlank() || form.required().isBlank() || form.date().isBlank()) {
      return null;
    }
    return previewModel(form.item(), form.required(), form.ordered(), form.date());
  }

  // ---- 余りと廃棄の見込み（BR28）----

  /** 入力が止まった後に、画面の一部だけを読み直すための部品。何も保存しない。 */
  @Screen
  @GetMapping(PATH + "/preview")
  ModelAndView preview(
      @RequestParam(defaultValue = "") String item,
      @RequestParam(defaultValue = "") String required,
      @RequestParam(defaultValue = "") String ordered,
      @RequestParam(defaultValue = "") String date) {
    var model = new HashMap<String, Object>();
    model.put("preview", previewModel(item, required, ordered, date));
    return Pages.show("staff/purchase-preview :: preview", model);
  }

  private Map<String, Object> previewModel(
      String item, String required, String ordered, String date) {
    var model = new HashMap<String, Object>();
    var count = InputNormalizer.integer(required);
    var orderedCount = ordered.isBlank() ? null : InputNormalizer.integer(ordered);
    var result =
        purchasing.preview(
            InputNormalizer.code(item), count, orderedCount, PurchaseViews.dateOf(date));
    if (result.isDone() && (ordered.isBlank() || orderedCount != null)) {
      model.put("value", result.value());
    } else {
      model.put("value", null);
      model.put(
          "reason",
          result.isDone()
              ? "発注する本数を整数で入れてください。"
              : PurchaseViews.firstMessage(result.refusal(), "見込みを出せません。"));
    }
    return model;
  }

  // ---- 記録 ----

  @PostMapping(PATH)
  ModelAndView record(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @RequestParam(defaultValue = "") String item,
      @RequestParam(defaultValue = "") String required,
      @RequestParam(defaultValue = "") String ordered,
      @RequestParam(defaultValue = "") String date,
      @RequestParam(defaultValue = "") String key,
      HttpServletRequest request) {
    var form = new Form(InputNormalizer.code(item), required, ordered, date, key);
    var shape = shapeErrors(form);
    if (!shape.isEmpty()) {
      return formWithErrors(422, form, shape);
    }
    var result =
        purchasing.record(
            identity.actor(),
            new NewPurchase(
                form.item(),
                InputNormalizer.integer(required),
                ordered.isBlank() ? null : InputNormalizer.integer(ordered),
                PurchaseViews.dateOf(date),
                key));
    if (result.isDone()) {
      return Pages.redirect(PATH + "/" + result.value().purchaseNumber() + "/recorded");
    }
    var refusal = result.refusal();
    RequestFacts.refuse(request, refusal.reason());
    return switch (refusal.reason()) {
      case Purchasing.DUPLICATE_SUBMISSION -> duplicate((PurchaseOrder) refusal.details());
      case Refusal.INVALID_INPUT ->
          formWithErrors(422, form, PurchaseViews.toFormFields(refusal.fieldErrors(), FIELDS));
      case Purchasing.LOCK_TIMEOUT ->
          formWithErrors(503, form, List.of(new FieldError("purchaseNumber", PurchaseViews.BUSY)));
      default -> throw new IllegalStateException("思いがけない断りです: " + refusal.reason());
    };
  }

  /** 範囲の外と型違いを、サービスへ渡す前に断る（NFR3.16、NFR3.17、NFR3.19）。 */
  private static List<FieldError> shapeErrors(Form form) {
    var errors = new ArrayList<FieldError>();
    if (InputNormalizer.integer(form.required()) == null) {
      errors.add(new FieldError("required", "必要な本数は 1 以上の整数を入れてください。"));
    }
    if (!form.ordered().isBlank() && InputNormalizer.integer(form.ordered()) == null) {
      errors.add(new FieldError("ordered", "発注する本数は整数を入れてください。"));
    }
    if (PurchaseViews.dateOf(form.date()) == null) {
      errors.add(new FieldError("date", "入荷予定日は 2026-04-10 のような形で入れてください。"));
    }
    if (!SubmissionKeyForm.isValid(form.key())) {
      errors.add(new FieldError("key", "送信の番号が正しくありません。画面を開き直してください。"));
    }
    return errors;
  }

  private ModelAndView formWithErrors(int status, Form form, List<FieldError> errors) {
    var model = page(form, new FormErrors(errors, LABELS), StatusFilter.ALL, null);
    return Pages.show("staff/purchases", status, model);
  }

  /** 二重の送信。何も増やさず、1 回目に記録した内容を示す（BR21.10）。 */
  private ModelAndView duplicate(PurchaseOrder first) {
    var model = page(Form.empty(), FormErrors.NONE, StatusFilter.ALL, null);
    model.put(
        "notice",
        "すでに記録しました: %s（%s、%d 本）。同じ内容を、もう一度記録することはしていません。"
            .formatted(first.purchaseNumber(), first.itemCode(), first.orderedQuantity()));
    return Pages.show("staff/purchases", model);
  }

  // ---- 記録の後の画面 ----

  @Screen
  @GetMapping(ONE + "/recorded")
  ModelAndView recorded(@PathVariable String number) {
    var order = find(number);
    var model = new HashMap<String, Object>();
    model.put("order", order);
    model.put("row", views.rowsOf(List.of(order)).getFirst());
    model.put("expected", JapaneseText.date(order.expectedArrivalDate()));
    return Pages.show("staff/purchase-recorded", model);
  }

  private PurchaseOrder find(String number) {
    return purchasing
        .find(number)
        .orElseThrow(() -> new FailureException(Failure.PURCHASE_NOT_FOUND));
  }

  // ---- 取り消し（BR23.4、BR23.5）----

  @Screen
  @GetMapping(ONE + "/cancel")
  ModelAndView confirmCancel(@PathVariable String number) {
    var order = find(number);
    var name = views.namesOf(List.of(order.itemCode())).getOrDefault(order.itemCode(), "");
    var heading = "%s の発注を取り消しますか".formatted(order.purchaseNumber());
    var base = factsOf(order, name);
    if (!order.isPending()) {
      return Confirmation.refuse(heading, base, stateMessage(order), PATH).show(422);
    }
    var impact = purchasing.cancelImpact(number).value();
    if (!impact.isAvailable()) {
      return Confirmation.retry(
              heading, base, "取り消しの影響を読み込めませんでした。", PATH + "/" + number + "/cancel", PATH)
          .show(200);
    }
    var facts = new ArrayList<>(base);
    facts.add(
        impact.newShortages().isEmpty()
            ? "取り消しで新しく生じる不足: ありません"
            : "取り消しで新しく生じる不足: "
                + String.join(
                    "、",
                    impact.newShortages().stream()
                        .map(gap ->
                            "%s に %d 本"
                                .formatted(JapaneseText.shortDate(gap.date()), gap.quantity()))
                        .toList()));
    facts.add("仕入先へは人が連絡してください: %s（%s）".formatted(order.supplierName(), order.supplierContact()));
    return Confirmation.ask(
            heading,
            facts,
            new Execution(PATH + "/" + number + "/cancel", "この発注を取り消す", order.version()),
            PATH)
        .show(200);
  }

  static List<String> factsOf(PurchaseOrder order, String itemName) {
    return List.of(
        "発注番号: " + order.purchaseNumber(),
        "単品: %s %s、発注 %d 本、入荷予定日 %s"
            .formatted(
                order.itemCode(),
                itemName,
                order.orderedQuantity(),
                JapaneseText.date(order.expectedArrivalDate())));
  }

  static String stateMessage(PurchaseOrder order) {
    return order.status().equals("received") ? "入荷済みの発注は取り消せません。" : "取り消し済みの発注は取り消せません。";
  }

  @PostMapping(ONE + "/cancel")
  ModelAndView cancel(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @PathVariable String number,
      @RequestParam(defaultValue = "") String version,
      HttpServletRequest request) {
    var readVersion = BasicInfoPages.readVersion(version);
    var result = purchasing.cancel(identity.actor(), number, readVersion);
    if (result.isDone()) {
      return Pages.redirect(PATH + "?saved=cancelled&number=" + BasicInfoPages.encode(number));
    }
    var refusal = result.refusal();
    RequestFacts.refuse(request, refusal.reason());
    var heading = "%s の発注を取り消せません".formatted(number);
    return switch (refusal.reason()) {
      case Refusal.NOT_FOUND -> throw new FailureException(Failure.PURCHASE_NOT_FOUND);
      case Refusal.CHANGED_BY_OTHER -> changed(refusal);
      case Refusal.INVALID_INPUT ->
          Confirmation.refuse(
                  heading, List.of(), PurchaseViews.firstMessage(refusal, "取り消せません。"), PATH)
              .show(422);
      case Purchasing.LOCK_TIMEOUT ->
          Confirmation.refuse(heading, List.of(), PurchaseViews.BUSY, PATH).show(503);
      default -> throw new IllegalStateException("思いがけない断りです: " + refusal.reason());
    };
  }

  static ModelAndView changed(Refusal refusal) {
    var conflict = (Conflict) refusal.details();
    var order = (PurchaseOrder) conflict.currentValue();
    return Confirmation.refuse(
            order.purchaseNumber() + " の発注は、先に変わっています",
            List.of(
                "今の状態: "
                    + order.status()
                    + "、入荷予定日 "
                    + JapaneseText.date(order.expectedArrivalDate())),
            "先に変わっています。最新の状態を確かめてください。",
            PATH)
        .show(409);
  }
}
