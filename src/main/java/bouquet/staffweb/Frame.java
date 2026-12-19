package bouquet.staffweb;

import bouquet.accounts.Accounts;
import bouquet.accounts.DisplayName;
import bouquet.shared.BusinessCalendar;
import bouquet.shared.JapaneseText;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 社内の共通の枠に示すもの。
 *
 * <p>氏名は、枠を描くときに初めて読む。失敗の画面では、保存場所を使わないため読まない。
 */
final class Frame {
  private final HttpServletRequest request;
  private final Accounts accounts;
  private final StaffWebRegistry registry;
  private final BusinessCalendar calendar;

  Frame(
      HttpServletRequest request,
      Accounts accounts,
      StaffWebRegistry registry,
      BusinessCalendar calendar) {
    this.request = request;
    this.accounts = accounts;
    this.registry = registry;
    this.calendar = calendar;
  }

  /** メニューの 1 項目。 */
  public record MenuLink(String label, String href, boolean isCurrent) {}

  /** ログイン中の担当者の氏名。ログインの画面と失敗の画面では null。 */
  public @Nullable String getStaffName() {
    var identity = RequestFacts.identityOf(request);
    if (identity == null || isFailure()) {
      return null;
    }
    var staffId = identity.actor().id();
    return accounts.getDisplayNames(List.of(staffId)).stream()
        .map(DisplayName::name)
        .findFirst()
        .orElse(staffId);
  }

  /** 画面を開いてから、操作がなければログインが切れるまでの秒数。 */
  public long getSessionSeconds() {
    return Accounts.IDLE_LIMIT.toSeconds();
  }

  /** メニュー。パスワードを決める前は、使えないため出さない。 */
  public List<MenuLink> getMenu() {
    var identity = RequestFacts.identityOf(request);
    if (identity == null || identity.mustChangePassword()) {
      return List.of();
    }
    var current = areaOf(RequestFacts.locationOf(request));
    return registry.menuFor(identity.actor().isAdmin()).stream()
        .map(item ->
            new MenuLink(item.label(), item.screen(), areaOf(item.screen()).equals(current)))
        .toList();
  }

  /** 確認用の日付で動いているときの知らせ（BR5.9）。 */
  public @Nullable String getDateNotice() {
    return calendar.isSpecified()
        ? "確認用の日付で動いています: 今日は " + JapaneseText.date(calendar.today()) + "です。"
        : null;
  }

  private boolean isFailure() {
    return request.getDispatcherType() == DispatcherType.ERROR;
  }

  /** 場所の初めの区切りまで。/basic-info/items と /basic-info/products は同じメニューに入る。 */
  private static String areaOf(String path) {
    return path.split("[/?]", 3)[1];
  }
}
