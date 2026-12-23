package bouquet.staffweb;

import bouquet.accounts.Accounts;
import bouquet.accounts.DisplayName;
import bouquet.catalog.CatalogRecord;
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
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.ModelAndView;

/** 基本情報（S8）と担当者（S10）に共通の、一覧と、保存の後の進み方。 */
@Component
class BasicInfoPages {
  static final String STOPPED = "stopped";
  static final String RESUMED = "resumed";
  static final String DELETED = "deleted";

  /** 自分を管理者から外した（F18）。 */
  static final String LEFT_ADMIN = "left-admin";

  private static final String REGISTERED = "registered";
  private static final String CHANGED = "changed";
  private static final String UNCHANGED = "unchanged";
  private static final Pattern CODE = Pattern.compile("[A-Z0-9-]{1,20}");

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

  /**
   * 「直す」の画面に出す、停止、解除、削除の欄。
   *
   * @param path 対象の場所。後に /stop などを付ける
   * @param version 画面を開いたときの版
   * @param isActive 画面を開いたときの状態
   */
  public record StatusPart(
      String path, int version, boolean isActive, boolean isUsed, ListPlace place) {}

  /** 画面を開いたときの状態。フォームが、見えない値で持つ。 */
  static boolean wasActive(HttpServletRequest request) {
    return !"false".equals(request.getParameter("readActive"));
  }

  /** 先に変わっていたときに並べる、状態の行。 */
  static Difference statusDifference(HttpServletRequest request, CatalogRecord current) {
    return new Difference(
        "status", "状態", statusText(current.isActive()), statusText(wasActive(request)));
  }

  /** 正しくない番号なら 1 ページ目とする。 */
  static int pageNumber(String page) {
    var number = InputNormalizer.integer(page);
    return number == null ? 1 : number;
  }

  /** 読んだときの版。フォームが持つ値なので、読めなければ壊れた要求として断る。 */
  static int readVersion(@Nullable String version) {
    var number = InputNormalizer.integer(version);
    if (number == null) {
      throw new FailureException(Failure.UNREADABLE);
    }
    return number;
  }

  /** 使っているか止めているかの文字（BR8.10）。 */
  static String statusText(boolean isActive) {
    return isActive ? "使用中" : "停止中";
  }

  /**
   * 一覧の画面。
   *
   * @param page ページ分けに使う、全部の件数と今の位置
   * @param rows 行に示すもの
   */
  ModelAndView list(
      String template, ListPlace place, Page<?> page, List<?> rows, @Nullable String notice) {
    var model = new HashMap<String, Object>();
    model.put("place", place);
    model.put("page", page);
    model.put("rows", rows);
    return show(template, 200, notice, model);
  }

  /** 切り替えのある画面。 */
  ModelAndView show(
      String template, int status, @Nullable String notice, Map<String, Object> more) {
    var model = new HashMap<>(more);
    model.put("tabs", registry.tabs());
    model.put("notice", notice);
    return Pages.show(template, status, model);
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
      case STOPPED -> target.get() + " を停止しました。";
      case RESUMED -> target.get() + " の停止を解除しました。";
      default -> null;
    };
  }

  /**
   * 保存か削除の結果の文。
   *
   * @param label 単品か商品
   * @param isFound そのコードのものが、今もあるか
   */
  static @Nullable String noticeOf(
      @Nullable String saved, String label, @Nullable String code, boolean isFound) {
    if (code == null || !CODE.matcher(code).matches()) {
      return null;
    }
    var target = label + " " + code;
    if (!isFound) {
      return DELETED.equals(saved) ? target + " を削除しました。" : null;
    }
    return noticeOf(saved, Optional.of(target));
  }

  /** 登録したものがある、一覧のページへ進める。 */
  static ModelAndView afterRegister(ListPlace place, int page, String code) {
    return afterSave(place, page, REGISTERED, code);
  }

  static ModelAndView afterChange(ListPlace place, int page, boolean isChanged, String code) {
    return afterSave(place, page, isChanged ? CHANGED : UNCHANGED, code);
  }

  static ModelAndView afterSave(ListPlace place, int page, String saved, String code) {
    return Pages.redirect(
        "%s?page=%d&saved=%s&code=%s%s"
            .formatted(place.path(), page, saved, encode(code), place.keepMore()));
  }

  static String encode(String value) {
    return URLEncoder.encode(value, StandardCharsets.UTF_8);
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
    var model = new HashMap<String, Object>();
    model.put("heading", heading);
    model.put("message", changedText(conflict));
    model.put("differences", differences);
    model.put("editPath", editPath);
    return Pages.show("staff/conflict", 409, model);
  }

  /** だれがいつ変えたかの文。担当者は、この PC の命令で変わることもある。 */
  String changedText(Conflict conflict) {
    var staffId = conflict.changedBy();
    var who = staffId == null ? "この PC の命令" : nameOf(staffId) + "さん";
    var changedAt = conflict.changedAt();
    var when =
        changedAt == null ? "" : " " + JapaneseText.timeSeenAt(changedAt, clock.instant()) + " に";
    return who + "が" + when + "変更しました。";
  }

  private String nameOf(String staffId) {
    return accounts.getDisplayNames(List.of(staffId)).stream()
        .map(DisplayName::name)
        .findFirst()
        .orElse(staffId);
  }
}
