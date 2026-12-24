package bouquet.customerweb;

import bouquet.accounts.CustomerAccounts;
import bouquet.accounts.CustomerIdentity;
import bouquet.accounts.CustomerName;
import bouquet.shared.BusinessCalendar;
import bouquet.web.FailureScreens;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** 得意先の画面の共通の枠に示すもの。氏名は、枠を描くときに初めて読む。失敗の画面では、保存場所を使わないため読まない。 */
@ControllerAdvice(basePackages = "bouquet.customerweb", assignableTypes = FailureScreens.class)
class CustomerFrame {
  /** 画面を開いてから、操作がなければログインが切れるまでの秒数。 */
  static final long SESSION_SECONDS = 60L * 60L;

  private final CustomerAccounts accounts;
  private final BusinessCalendar calendar;

  CustomerFrame(CustomerAccounts accounts, BusinessCalendar calendar) {
    this.accounts = accounts;
    this.calendar = calendar;
  }

  /** 枠の値。 */
  public record Frame(
      @Nullable String customerName,
      boolean isLoggedIn,
      boolean canUseMenu,
      long sessionSeconds,
      @Nullable String dateNotice) {}

  @ModelAttribute("shopFrame")
  Frame frame(HttpServletRequest request) {
    var identity = (CustomerIdentity) request.getAttribute(CustomerGateFilter.IDENTITY);
    var isFailure = request.getDispatcherType() == DispatcherType.ERROR;
    var notice = calendar.isSpecified() ? "確認用の日付 " + calendar.today() + " で動いています。" : null;
    if (identity == null || isFailure) {
      return new Frame(null, false, false, SESSION_SECONDS, notice);
    }
    var name =
        accounts.getCustomerNames(List.of(identity.actor().id())).stream()
            .map(CustomerName::name)
            .filter(java.util.Objects::nonNull)
            .findFirst()
            .orElse(null);
    return new Frame(name, true, !identity.mustChangePassword(), SESSION_SECONDS, notice);
  }
}
