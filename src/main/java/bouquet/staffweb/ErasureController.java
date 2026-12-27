package bouquet.staffweb;

import bouquet.accounts.StaffIdentity;
import bouquet.ordering.UnshippedOrder;
import bouquet.ordering.calculation.OrderStates;
import bouquet.privacy.ErasureOutcome;
import bouquet.privacy.ErasurePreview;
import bouquet.privacy.PrivacyProtection;
import bouquet.shared.Refusal;
import bouquet.shared.Result;
import bouquet.shared.database.BusyException;
import bouquet.staffweb.Confirmation.Execution;
import jakarta.servlet.http.HttpServletRequest;
import java.util.HashMap;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/**
 * S9 の「個人情報を消す」（BR46.1、BR46.6、BR47.3、AC9.2.2、AC9.2.3）。社内の担当者なら、だれでも使える。
 *
 * <p>確かめの小窓（GET）は何も変えない。実行（POST）は、小窓を開いたときの得意先の版を送る。結果は、画面の上の状態（成功）か、断りの理由で示す。
 */
@Controller
class ErasureController {
  static final String PATH = CustomerSearchController.PATH;
  private static final Pattern CUSTOMER_ID = Pattern.compile("[0-9a-f]{32}");
  private static final String HEADING_REFUSED = "個人情報を消せません";
  private static final String TEMPLATE = "customers/erasure-confirmation";

  private final PrivacyProtection privacy;
  private final bouquet.accounts.CustomerAccounts customers;

  ErasureController(PrivacyProtection privacy, bouquet.accounts.CustomerAccounts customers) {
    this.privacy = privacy;
    this.customers = customers;
  }

  /** 注文番号と状態と、S6 へのリンク。 */
  public record OrderLink(String orderNumber, String status, String href) {}

  @Screen
  @GetMapping(PATH + "/{customerId}/erasure")
  ModelAndView confirm(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @PathVariable String customerId) {
    checkId(customerId);
    Result<ErasurePreview> found;
    try {
      found = privacy.previewErasure(identity.actor(), customerId);
    } catch (BusyException e) {
      return refuse(PrivacyMessages.BUSY, List.of(), List.of(), 503);
    }
    if (!found.isDone()) {
      throw new FailureException(Failure.CUSTOMER_NOT_FOUND);
    }
    var preview = found.value();
    var version = versionOf(identity, customerId);
    if (preview.alreadyErased()) {
      return refuse(PrivacyMessages.ALREADY_ERASED, List.of(), List.of(), 409);
    }
    if (!preview.unshippedOrders().isEmpty()) {
      return refuse(PrivacyMessages.UNSHIPPED, List.of(), links(preview.unshippedOrders()), 422);
    }
    if (preview.orderCount() > bouquet.privacy.calculation.ErasureLimits.MAX_ORDERS) {
      return refuse(PrivacyMessages.tooManyOrders(), List.of(), List.of(), 422);
    }
    var facts =
        List.of(
            "過去の受注: %d 件".formatted(preview.orderCount()),
            PrivacyMessages.WILL_VANISH,
            PrivacyMessages.WILL_REMAIN,
            PrivacyMessages.IRREVERSIBLE);
    var model = new HashMap<String, Object>();
    model.put("heading", "この得意先の個人情報を消しますか");
    model.put("facts", facts);
    model.put("refusal", null);
    model.put("orders", List.<OrderLink>of());
    model.put(
        "execution",
        new Execution(
            PATH + "/" + customerId + "/erasure", PrivacyMessages.EXECUTE_LABEL, version));
    model.put("back", PATH);
    return Pages.show(TEMPLATE, model);
  }

  @Screen
  @PostMapping(PATH + "/{customerId}/erasure")
  ModelAndView erase(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @PathVariable String customerId,
      @RequestParam(defaultValue = "") String version,
      HttpServletRequest request) {
    checkId(customerId);
    var readVersion = BasicInfoPages.readVersion(version);
    Result<ErasureOutcome> result;
    try {
      result = privacy.requestErasure(identity.actor(), customerId, readVersion);
    } catch (BusyException e) {
      return refuse(PrivacyMessages.BUSY, List.of(), List.of(), 503);
    }
    if (result.isDone()) {
      return outcome(result.value());
    }
    var reason = result.refusal().reason();
    RequestFacts.refuse(request, reason);
    return switch (reason) {
      case Refusal.NOT_FOUND -> throw new FailureException(Failure.CUSTOMER_NOT_FOUND);
      case Refusal.CHANGED_BY_OTHER ->
          refuse(PrivacyMessages.CHANGED_BY_OTHER, List.of(), List.of(), 409);
      case "too-many-orders" -> refuse(PrivacyMessages.tooManyOrders(), List.of(), List.of(), 422);
      case "ledger-unavailable" ->
          refuse(PrivacyMessages.LEDGER_UNAVAILABLE, List.of(), List.of(), 503);
      case "lock-timeout", "service-suspended" ->
          refuse(PrivacyMessages.BUSY, List.of(), List.of(), 503);
      default -> refuse(PrivacyMessages.BUSY, List.of(), List.of(), 503);
    };
  }

  /** 止まった求めの続き（「もう一度行う」）。版は送らない。 */
  @Screen
  @PostMapping(PATH + "/{customerId}/erasure/resume")
  ModelAndView resume(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @PathVariable String customerId,
      HttpServletRequest request) {
    checkId(customerId);
    Result<ErasureOutcome> result;
    try {
      result = privacy.resumeErasureOfCustomer(identity.actor(), customerId);
    } catch (BusyException e) {
      return refuse(PrivacyMessages.BUSY, List.of(), List.of(), 503);
    }
    if (result.isDone()) {
      var outcome = result.value();
      if (outcome.result() == ErasureOutcome.Kind.COMPLETED) {
        return Pages.redirect(PATH + "?erasure=resumed");
      }
      return outcome(outcome);
    }
    var reason = result.refusal().reason();
    RequestFacts.refuse(request, reason);
    if (reason.equals(Refusal.NOT_FOUND)) {
      return refuse(PrivacyMessages.RESUME_NOTHING, List.of(), List.of(), 404);
    }
    return refuse(
        reason.equals("ledger-unavailable")
            ? PrivacyMessages.LEDGER_UNAVAILABLE
            : PrivacyMessages.BUSY,
        List.of(),
        List.of(),
        503);
  }

  private ModelAndView outcome(ErasureOutcome outcome) {
    return switch (outcome.result()) {
      case COMPLETED -> Pages.redirect(PATH + "?erasure=completed");
      case ALREADY_ERASED -> refuse(PrivacyMessages.ALREADY_ERASED, List.of(), List.of(), 409);
      case IN_PROGRESS -> refuse(PrivacyMessages.IN_PROGRESS, List.of(), List.of(), 409);
      case INTERRUPTED -> refuse(PrivacyMessages.INTERRUPTED, List.of(), List.of(), 503);
      case DECLINED ->
          outcome.unshippedOrders().isEmpty()
              ? refuse(PrivacyMessages.SUSPENDED, List.of(), List.of(), 503)
              : refuse(PrivacyMessages.UNSHIPPED, List.of(), links(outcome.unshippedOrders()), 422);
    };
  }

  private ModelAndView refuse(String text, List<String> facts, List<OrderLink> orders, int status) {
    var model = new HashMap<String, Object>();
    model.put("heading", HEADING_REFUSED);
    model.put("facts", facts);
    model.put("refusal", text);
    model.put("orders", orders);
    model.put("execution", null);
    model.put("back", PATH);
    return Pages.show(TEMPLATE, status, model);
  }

  private static List<OrderLink> links(List<UnshippedOrder> orders) {
    return orders.stream()
        .map(order ->
            new OrderLink(
                order.orderNumber(),
                OrderStates.labelOf(order.status()),
                OrderNotices.ORDERS + "/" + BasicInfoPages.encode(order.orderNumber())))
        .toList();
  }

  private int versionOf(StaffIdentity identity, String customerId) {
    return customers.getCustomers(identity.actor(), List.of(customerId)).value().stream()
        .findFirst()
        .orElseThrow(() -> new FailureException(Failure.CUSTOMER_NOT_FOUND))
        .version();
  }

  private static void checkId(String customerId) {
    if (!CUSTOMER_ID.matcher(customerId).matches()) {
      throw new FailureException(Failure.CUSTOMER_NOT_FOUND);
    }
  }
}
