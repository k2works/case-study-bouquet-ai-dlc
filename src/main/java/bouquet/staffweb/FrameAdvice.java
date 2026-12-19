package bouquet.staffweb;

import bouquet.accounts.Accounts;
import bouquet.shared.BusinessCalendar;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** すべての画面に、共通の枠を渡す。 */
@ControllerAdvice
class FrameAdvice {
  private final Accounts accounts;
  private final StaffWebRegistry registry;
  private final BusinessCalendar calendar;

  FrameAdvice(Accounts accounts, StaffWebRegistry registry, BusinessCalendar calendar) {
    this.accounts = accounts;
    this.registry = registry;
    this.calendar = calendar;
  }

  @ModelAttribute("frame")
  Frame frame(HttpServletRequest request) {
    return new Frame(request, accounts, registry, calendar);
  }
}
