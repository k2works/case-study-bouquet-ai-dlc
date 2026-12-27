package bouquet.staffweb;

import bouquet.accounts.CustomerAccounts;
import bouquet.accounts.CustomerRecord;
import bouquet.accounts.StaffIdentity;
import bouquet.accounts.TemporaryPassword;
import bouquet.privacy.PrivacyProtection;
import bouquet.shared.JapaneseText;
import bouquet.shared.Refusal;
import bouquet.shared.Result;
import bouquet.shared.database.BusyException;
import bouquet.staffweb.Confirmation.Execution;
import jakarta.servlet.http.HttpServletRequest;
import java.util.HashMap;
import java.util.List;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/**
 * 得意先の検索と仮のパスワード（S9、US2.4、BR29.7）。社内の担当者なら、だれでも使える。
 *
 * <p>検索の語は、記録に出さない（要求の場所には、語を含む文字を残さない）。仮のパスワードの値は、発行の答えの 1 回だけ示す。
 */
@Controller
class CustomerSearchController {
  static final String PATH = OrderNotices.CUSTOMERS;
  private static final Pattern CUSTOMER_ID = Pattern.compile("[0-9a-f]{32}");

  private final CustomerAccounts customers;
  private final PrivacyProtection privacy;

  CustomerSearchController(CustomerAccounts customers, PrivacyProtection privacy) {
    this.customers = customers;
    this.privacy = privacy;
  }

  /** 画面に示す得意先 1 人。 */
  public record Row(
      String customerId,
      String name,
      String email,
      String state,
      boolean canIssue,
      boolean anonymized) {}

  /** 途中で止まっている求めの 1 行。得意先の番号と求めた日だけ。 */
  public record Stalled(String customerId, String requestedOn) {}

  @Screen
  @GetMapping(PATH)
  ModelAndView search(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @RequestParam(defaultValue = "") String q,
      @RequestParam(required = false) String erasure,
      HttpServletRequest request) {
    var word = q.strip();
    var model = new HashMap<String, Object>();
    model.put("q", word);
    model.put("searched", !word.isEmpty());
    model.put("rows", List.<Row>of());
    model.put("message", null);
    model.put("status", statusOf(erasure));
    model.put("stalled", stalled(identity));
    if (word.isEmpty()) {
      return Pages.show("customers/customers", model);
    }
    try {
      var ids = customers.findCustomersByName(word);
      var found = customers.getCustomers(identity.actor(), ids);
      model.put("rows", found.value().stream().map(CustomerSearchController::rowOf).toList());
    } catch (BusyException e) {
      model.put("message", "ただいま混み合っているため、探せませんでした。しばらくしてから、もう一度お試しください。");
      return Pages.show("customers/customers", 503, model);
    }
    return Pages.show("customers/customers", model);
  }

  private static Row rowOf(CustomerRecord record) {
    var state = record.isAnonymized() ? "個人情報を消去済み" : record.isActive() ? "使用中" : "停止中";
    // 消去済みかどうかは anonymized_at で決める。欄が空かどうかでは決めない（BR51.1）。
    var erased = record.isAnonymized();
    return new Row(
        record.customerId(),
        erased ? PrivacyMessages.ERASED_SHORT : String.valueOf(record.name()),
        erased ? PrivacyMessages.ERASED_SHORT : String.valueOf(record.email()),
        state,
        record.isActive() && !erased,
        erased);
  }

  private static @Nullable String statusOf(@Nullable String erasure) {
    if ("completed".equals(erasure)) {
      return PrivacyMessages.COMPLETED;
    }
    return "resumed".equals(erasure) ? PrivacyMessages.RESUMED : null;
  }

  /** 止まっている求め。読めなければ、枠を出さない（検索は止めない）。 */
  private List<Stalled> stalled(StaffIdentity identity) {
    try {
      var found = privacy.listStalledRequests(identity.actor());
      if (!found.isDone()) {
        return List.of();
      }
      return found.value().stream()
          .map(row -> new Stalled(row.customerId(), JapaneseText.date(row.requestedOn())))
          .toList();
    } catch (BusyException e) {
      return List.of();
    }
  }

  @Screen
  @GetMapping(PATH + "/{customerId}/temporary-password")
  ModelAndView openTemporaryPassword(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @PathVariable String customerId) {
    var record = recordOf(identity, customerId);
    if (!record.isActive() || record.isAnonymized()) {
      return Confirmation.refuse("仮のパスワードを出せません", List.of(), "停止中か、個人情報を消去した得意先には出せません。", PATH)
          .show(409);
    }
    var execution =
        new Execution(
            PATH + "/" + customerId + "/temporary-password", "仮のパスワードを出す", record.version());
    return Confirmation.ask(
            record.name() + " 様の仮のパスワードを出しますか",
            List.of(
                "メールアドレス: " + record.email(),
                "前のパスワードは、すぐに使えなくなり、ログイン中の端末も終わります。",
                "本人からの依頼であることを確かめましたか。"),
            execution,
            PATH)
        .show(200);
  }

  @PostMapping(PATH + "/{customerId}/temporary-password")
  ModelAndView issue(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @PathVariable String customerId,
      @RequestParam(defaultValue = "") String version,
      HttpServletRequest request) {
    var readVersion = BasicInfoPages.readVersion(version);
    Result<TemporaryPassword> result;
    try {
      result = customers.issueTemporaryPassword(identity.actor(), customerId, readVersion);
    } catch (BusyException e) {
      return Confirmation.refuse(
              "仮のパスワードを出せませんでした", List.of(), "ただいま混み合っています。しばらくしてから、もう一度お試しください。", PATH)
          .show(503);
    }
    if (result.isDone()) {
      var model = new HashMap<String, Object>();
      model.put("password", result.value().password().reveal());
      model.put("expiresAt", JapaneseText.dateTime(result.value().expiresAt()));
      return Pages.show("customers/temporary-password", model);
    }
    var reason = result.refusal().reason();
    RequestFacts.refuse(request, reason);
    if (reason.equals(Refusal.NOT_FOUND)) {
      throw new FailureException(Failure.CUSTOMER_NOT_FOUND);
    }
    var text =
        reason.equals(CustomerAccounts.ACCOUNT_STOPPED)
            ? "停止中か、個人情報を消去した得意先には出せません。"
            : "ほかの人が先に変更しました。検索し直して、もう一度お試しください。";
    return Confirmation.refuse("仮のパスワードを出せませんでした", List.of(), text, PATH).show(409);
  }

  private CustomerRecord recordOf(StaffIdentity identity, String customerId) {
    if (!CUSTOMER_ID.matcher(customerId).matches()) {
      throw new FailureException(Failure.CUSTOMER_NOT_FOUND);
    }
    return customers.getCustomers(identity.actor(), List.of(customerId)).value().stream()
        .findFirst()
        .orElseThrow(() -> new FailureException(Failure.CUSTOMER_NOT_FOUND));
  }
}
