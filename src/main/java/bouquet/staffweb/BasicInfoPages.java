package bouquet.staffweb;

import bouquet.accounts.Accounts;
import bouquet.accounts.DisplayName;
import bouquet.shared.Conflict;
import bouquet.shared.InputNormalizer;
import bouquet.shared.JapaneseText;
import bouquet.shared.Page;
import bouquet.shared.Refusal;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.ModelAndView;

/** 基本情報（S8）の 3 つの切り替えに共通の、一覧と、保存の後の進み方。 */
@Component
class BasicInfoPages {
  private static final String REGISTERED = "registered";
  private static final String CHANGED = "changed";
  private static final String UNCHANGED = "unchanged";

  private final StaffWebRegistry registry;
  private final Accounts accounts;
  private final Clock clock;

  BasicInfoPages(StaffWebRegistry registry, Accounts accounts, Clock clock) {
    this.registry = registry;
    this.accounts = accounts;
    this.clock = clock;
  }

  /** 先に変わっていたときに並べる、1 つの項目。 */
  public record Difference(String field, String label, String current, String own) {}

  /** 正しくない番号なら 1 ページ目とする。 */
  static int pageNumber(String page) {
    var number = InputNormalizer.integer(page);
    return number == null ? 1 : number;
  }

  /** 読んだときの版。フォームが持つ値なので、読めなければ壊れた要求として断る。 */
  static int readVersion(String version) {
    var number = InputNormalizer.integer(version);
    if (number == null) {
      throw new FailureException(Failure.UNREADABLE);
    }
    return number;
  }

  /**
   * 一覧の画面。
   *
   * @param page ページ分けに使う、全部の件数と今の位置
   * @param rows 行に示すもの
   */
  ModelAndView list(String template, Page<?> page, List<?> rows, @Nullable String notice) {
    var model = new HashMap<String, Object>();
    model.put("tabs", registry.tabs());
    model.put("page", page);
    model.put("rows", rows);
    model.put("notice", notice);
    return Pages.show(template, model);
  }

  /**
   * 保存の結果の文。場所に書かれた値は信じず、登録があることを確かめてから示す。
   *
   * @param target 「単品 BA001」のような、保存したものの名前。なければ空
   */
  static @Nullable String noticeOf(@Nullable String saved, Optional<String> target) {
    if (saved == null || target.isEmpty()) {
      return null;
    }
    return switch (saved) {
      case REGISTERED -> target.get() + " を登録しました。";
      case CHANGED -> target.get() + " を変更しました。";
      case UNCHANGED -> "変更はありません。";
      default -> null;
    };
  }

  /** 登録したものがある、一覧のページへ進める。 */
  static ModelAndView afterRegister(String list, int page, String code) {
    return afterSave(list, page, REGISTERED, code);
  }

  static ModelAndView afterChange(String list, int page, boolean isChanged, String code) {
    return afterSave(list, page, isChanged ? CHANGED : UNCHANGED, code);
  }

  private static ModelAndView afterSave(String list, int page, String saved, String code) {
    var encoded = URLEncoder.encode(code, StandardCharsets.UTF_8);
    return Pages.redirect("%s?page=%d&saved=%s&code=%s".formatted(list, page, saved, encoded));
  }

  /** 入力の誤りのほかの断りを、決まった失敗の画面か、先に変わったことの画面にする。 */
  static Conflict conflictIn(HttpServletRequest request, Refusal refusal, Failure notFound) {
    RequestFacts.refuse(request, refusal.reason());
    if (refusal.details() instanceof Conflict conflict) {
      return conflict;
    }
    throw refusal.reason().equals(Refusal.NOT_FOUND)
        ? new FailureException(notFound)
        : new IllegalStateException("思いがけない断りです: " + refusal.reason());
  }

  /** 先にほかの人が変えていたとき。今の値と自分の値を並べる（BR1.5）。 */
  ModelAndView conflict(
      String heading, String editPath, Conflict conflict, List<Difference> differences) {
    var name =
        accounts.getDisplayNames(List.of(conflict.changedBy())).stream()
            .map(DisplayName::name)
            .findFirst()
            .orElse(conflict.changedBy());
    var time = JapaneseText.timeSeenAt(conflict.changedAt(), clock.instant());
    var model = new HashMap<String, Object>();
    model.put("heading", heading);
    model.put("message", "%sさんが %s に変更しました。".formatted(name, time));
    model.put("differences", differences);
    model.put("editPath", editPath);
    return Pages.show("staff/conflict", 409, model);
  }
}
