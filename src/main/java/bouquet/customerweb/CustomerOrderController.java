package bouquet.customerweb;

import bouquet.accounts.CustomerIdentity;
import bouquet.ordering.Alternatives;
import bouquet.ordering.OrderDraft;
import bouquet.ordering.OrderDrafts;
import bouquet.ordering.OrderRequest;
import bouquet.ordering.Ordering;
import bouquet.ordering.Review;
import bouquet.shared.JapaneseText;
import bouquet.shared.Refusal;
import bouquet.shared.database.BusyException;
import bouquet.web.RequestFacts;
import jakarta.servlet.http.HttpServletRequest;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/** 注文の入力、確かめ、確定（C3）と、完了と履歴（C4）。 */
@Controller
class CustomerOrderController {
  private static final String BUSY_MESSAGE = "ただいま混み合っています。入力は残してあります。しばらくしてから、もう一度お試しください。";

  private final Ordering ordering;
  private final OrderDrafts drafts;
  private final ShopContactView contact;
  private final bouquet.ordering.SweepThrottle sweep;

  CustomerOrderController(
      Ordering ordering,
      OrderDrafts drafts,
      ShopContactView contact,
      bouquet.ordering.SweepThrottle sweep) {
    this.ordering = ordering;
    this.drafts = drafts;
    this.contact = contact;
    this.sweep = sweep;
  }

  /** 入力の欄に戻す値。 */
  public record Form(
      String productCode,
      String deliveryDate,
      String recipientName,
      String recipientAddress,
      String recipientPhone,
      String senderName,
      String message) {}

  // ---- 入力（C3） ----

  @GetMapping(CustomerPaths.ORDER)
  @CustomerScreen
  ModelAndView open(
      @RequestParam(required = false) @Nullable String product,
      @RequestParam(required = false) @Nullable String date,
      @RequestParam(required = false) @Nullable String copy,
      @RequestAttribute(CustomerGateFilter.IDENTITY) CustomerIdentity identity) {
    var customerId = identity.actor().id();
    var loaded = drafts.loadDraft(customerId).orElse(OrderDraft.empty());
    var saved =
        "previous".equals(copy)
            ? drafts
                .previousDestination(customerId)
                .map(previous ->
                    new OrderDraft(
                        loaded.productCode(),
                        loaded.deliveryDate(),
                        previous.recipientName(),
                        previous.recipientAddress(),
                        previous.recipientPhone(),
                        previous.senderName(),
                        loaded.message(),
                        null))
                .orElse(loaded)
            : loaded;
    var form =
        new Form(
            product != null ? product : nullToEmpty(saved.productCode()),
            date != null
                ? date
                : saved.deliveryDate() == null ? "" : saved.deliveryDate().toString(),
            saved.recipientName(),
            saved.recipientAddress(),
            saved.recipientPhone(),
            saved.senderName(),
            saved.message());
    return inputPage(200, form, Errors.NONE, null);
  }

  /** 入力を保存して、同じ画面に戻る。 */
  @PostMapping(CustomerPaths.ORDER + "/draft")
  ModelAndView saveDraft(
      OrderFields fields,
      @RequestAttribute(CustomerGateFilter.IDENTITY) CustomerIdentity identity) {
    drafts.saveDraft(identity.actor().id(), fields.toDraft());
    return CustomerPages.redirect(CustomerPaths.ORDER);
  }

  // ---- 確かめ ----

  @PostMapping(CustomerPaths.ORDER + "/review")
  ModelAndView review(
      OrderFields fields,
      @RequestAttribute(CustomerGateFilter.IDENTITY) CustomerIdentity identity,
      HttpServletRequest request) {
    var result = ordering.reviewOrder(identity.actor(), fields.toRequest(""));
    if (!result.isDone()) {
      RequestFacts.refuse(request, result.refusal().reason());
      return inputPage(422, fields.toForm(), new Errors(result.refusal().fieldErrors()), null);
    }
    return reviewPage(200, result.value(), UUID.randomUUID().toString(), null);
  }

  // ---- 確定 ----

  @PostMapping(CustomerPaths.ORDER)
  ModelAndView confirm(
      OrderFields fields,
      @RequestParam(defaultValue = "") String submissionKey,
      @RequestAttribute(CustomerGateFilter.IDENTITY) CustomerIdentity identity,
      HttpServletRequest request) {
    var order = fields.toRequest(submissionKey);
    bouquet.shared.Result<bouquet.ordering.Confirmed> result;
    try {
      result = ordering.confirmOrder(identity.actor(), order);
    } catch (BusyException e) {
      RequestFacts.refuse(request, "lock-timeout");
      return busyPage(order);
    }
    if (result.isDone()) {
      return CustomerPages.redirect(
          CustomerPaths.ORDERS + "/" + result.value().order().orderNumber() + "?placed=1");
    }
    var refusal = result.refusal();
    RequestFacts.refuse(request, refusal.reason());
    return switch (refusal.reason()) {
      case Ordering.MATERIALS_NOT_AVAILABLE -> unavailablePage(order, refusal);
      case "lock-timeout", "try-again" -> busyPage(order);
      case Refusal.INVALID_INPUT -> invalidPage(order, refusal);
      case "order-number-exhausted" -> messagePage(503, "ただいまご注文をお受けできません。お店にご連絡ください。");
      default -> messagePage(403, "ご注文を確定できませんでした。ログインし直してから、もう一度お試しください。");
    };
  }

  private ModelAndView invalidPage(OrderRequest order, Refusal refusal) {
    var errors = new Errors(refusal.fieldErrors());
    if (errors.of("submissionKey") != null) {
      // 送信ごとの番号の問題は、確かめの画面を開き直して直す。
      return inputPage(
          422, new OrderFields(order).toForm(), errors, "確定の画面を開き直しました。内容を確かめて、もう一度お進みください。");
    }
    return inputPage(422, new OrderFields(order).toForm(), errors, null);
  }

  private ModelAndView busyPage(OrderRequest order) {
    var model = new HashMap<String, Object>();
    model.put("message", BUSY_MESSAGE);
    model.put("form", new OrderFields(order).toForm());
    model.put("submissionKey", order.submissionKey());
    return CustomerPages.show("shop/busy", 503, model);
  }

  private ModelAndView unavailablePage(OrderRequest order, Refusal refusal) {
    var alternatives = refusal.details() instanceof Alternatives found ? found : null;
    var model = new HashMap<String, Object>();
    model.put("productCode", order.productCode());
    model.put(
        "deliveryDate",
        order.deliveryDate() == null ? "" : JapaneseText.date(order.deliveryDate()));
    var dates =
        alternatives == null
            ? List.<Map<String, String>>of()
            : alternatives.deliveryDates().stream()
                .map(date -> Map.of("value", date.toString(), "label", JapaneseText.date(date)))
                .toList();
    model.put("alternatives", dates);
    model.put("isCalculated", alternatives != null && alternatives.isCalculated());
    model.put("contact", contact.read());
    return CustomerPages.show("shop/unavailable", 409, model);
  }

  private ModelAndView messagePage(int status, String message) {
    var model = new HashMap<String, Object>();
    model.put("message", message);
    model.put("requestNumber", "");
    model.put("canReload", false);
    model.put("home", CustomerPaths.PRODUCTS);
    return CustomerPages.show("shop/failure", status, model);
  }

  // ---- 完了と履歴（C4） ----

  @GetMapping(CustomerPaths.ORDERS)
  @CustomerScreen
  ModelAndView history(
      @RequestParam(defaultValue = "1") int page,
      @RequestAttribute(CustomerGateFilter.IDENTITY) CustomerIdentity identity) {
    sweep.trigger();
    var found = ordering.listHistory(identity.actor(), page);
    var last = Math.max(1, (found.total() + found.limit() - 1) / found.limit());
    var current = found.offset() / found.limit() + 1;
    var model = new HashMap<String, Object>();
    model.put("orders", found.items().stream().map(OrderView::of).toList());
    model.put("total", found.total());
    model.put("page", current);
    model.put("hasPrevious", current > 1);
    model.put("hasNext", current < last);
    model.put("contact", contact.read());
    return CustomerPages.show("shop/orders", model);
  }

  @GetMapping(CustomerPaths.ORDERS + "/{orderNumber}")
  @CustomerScreen
  ModelAndView detail(
      @PathVariable String orderNumber,
      @RequestParam(defaultValue = "") String placed,
      @RequestAttribute(CustomerGateFilter.IDENTITY) CustomerIdentity identity) {
    var found = ordering.getOrder(identity.actor(), orderNumber);
    if (!found.isDone()) {
      // 他人の番号と、ない番号は、同じ答えにする（BR33.2）。
      throw new CustomerFailureException(CustomerFailure.ORDER_NOT_FOUND);
    }
    var model = new HashMap<String, Object>();
    model.put("order", OrderView.of(found.value()));
    model.put("isPlaced", placed.equals("1"));
    model.put("contact", contact.read());
    return CustomerPages.show("shop/order-detail", model);
  }

  // ---- 画面 ----

  private ModelAndView inputPage(int status, Form form, Errors errors, @Nullable String message) {
    var model = new HashMap<String, Object>();
    model.put("form", form);
    model.put("errors", errors);
    model.put("message", message);
    model.put("maxName", 50);
    model.put("maxAddress", 100);
    model.put("maxMessage", 100);
    return CustomerPages.show("shop/order-input", status, model);
  }

  private ModelAndView reviewPage(int status, Review review, String key, @Nullable String message) {
    var model = new HashMap<String, Object>();
    model.put("review", review);
    model.put("price", JapaneseText.money(review.price()));
    model.put("deliveryLabel", JapaneseText.date(review.deliveryDate()));
    model.put("shipLabel", JapaneseText.date(review.shipDate()));
    model.put("submissionKey", key);
    model.put("message", message);
    return CustomerPages.show("shop/order-review", status, model);
  }

  private static String nullToEmpty(@Nullable String value) {
    return value == null ? "" : value;
  }

  /** 画面から送られる入力。確かめは受け付ける側が行うため、ここでは形だけを整える。 */
  public static class OrderFields {
    private String productCode = "";
    private String deliveryDate = "";
    private String recipientName = "";
    private String recipientAddress = "";
    private String recipientPhone = "";
    private String senderName = "";
    private String message = "";

    public OrderFields() {}

    OrderFields(OrderRequest request) {
      productCode = request.productCode();
      deliveryDate = request.deliveryDate() == null ? "" : request.deliveryDate().toString();
      recipientName = request.recipientName();
      recipientAddress = request.recipientAddress();
      recipientPhone = request.recipientPhone();
      senderName = request.senderName();
      message = request.message();
    }

    public void setProductCode(String value) {
      productCode = value;
    }

    public void setDeliveryDate(String value) {
      deliveryDate = value;
    }

    public void setRecipientName(String value) {
      recipientName = value;
    }

    public void setRecipientAddress(String value) {
      recipientAddress = value;
    }

    public void setRecipientPhone(String value) {
      recipientPhone = value;
    }

    public void setSenderName(String value) {
      senderName = value;
    }

    public void setMessage(String value) {
      message = value;
    }

    Form toForm() {
      return new Form(
          productCode,
          deliveryDate,
          recipientName,
          recipientAddress,
          recipientPhone,
          senderName,
          message);
    }

    OrderDraft toDraft() {
      return new OrderDraft(
          productCode.isBlank() ? null : productCode,
          parsedDate(),
          recipientName,
          recipientAddress,
          recipientPhone,
          senderName,
          message,
          null);
    }

    OrderRequest toRequest(String submissionKey) {
      return new OrderRequest(
          submissionKey,
          productCode,
          parsedDate(),
          recipientName,
          recipientAddress,
          recipientPhone,
          senderName,
          message);
    }

    private @Nullable LocalDate parsedDate() {
      try {
        return deliveryDate.isBlank() ? null : LocalDate.parse(deliveryDate);
      } catch (DateTimeException e) {
        return null;
      }
    }
  }
}
