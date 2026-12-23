package bouquet.staffweb;

import bouquet.accounts.Accounts;
import bouquet.accounts.StaffIdentity;
import bouquet.accounts.StaffMembers;
import bouquet.accounts.StaffRecord;
import bouquet.accounts.TemporaryPassword;
import bouquet.shared.Conflict;
import bouquet.shared.InputNormalizer;
import bouquet.shared.JapaneseText;
import bouquet.shared.Refusal;
import bouquet.shared.Result;
import bouquet.staffweb.BasicInfoPages.Difference;
import bouquet.staffweb.Confirmation.Execution;
import jakarta.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/**
 * 担当者（S10）。管理者だけが使える。
 *
 * <p>関門が、この下の場所をまとめて断る。操作する部品も、操作ごとに確かめ直す（BR11.1）。
 */
@Controller
class StaffMemberController {
  private static final String LIST = StaffGateFilter.STAFF_MEMBERS;
  private static final String ONE = LIST + "/{staffId}";
  private static final ListPlace PLACE = new ListPlace(LIST, false);
  private static final String EDIT_HEADING = "担当者を直す";
  private static final String OWN = "自分の担当者IDです。";
  private static final Map<String, String> LABELS = Map.of("name", "氏名");

  private final StaffMembers members;
  private final BasicInfoPages pages;

  StaffMemberController(StaffMembers members, BasicInfoPages pages) {
    this.members = members;
    this.pages = pages;
  }

  /** 担当者のフォームに入れた文字。 */
  public record Form(String staffId, String name, boolean isAdmin) {}

  // ---- 一覧 ----

  @Screen
  @GetMapping(LIST)
  ModelAndView list(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @RequestParam(defaultValue = "1") String page,
      @RequestParam(required = false) @Nullable String saved,
      @RequestParam(required = false) @Nullable String code,
      HttpServletRequest request) {
    var actor = identity.actor();
    var found = valueOf(request, members.list(actor, BasicInfoPages.pageNumber(page)));
    var target =
        Optional.ofNullable(code)
            .map(staffId -> members.find(actor, staffId))
            .filter(Result::isDone)
            .map(staff -> "担当者 " + staff.value().staffId());
    return pages.list(
        "staff/staff-members", PLACE, found, found.items(), BasicInfoPages.noticeOf(saved, target));
  }

  // ---- 登録 ----

  @Screen
  @GetMapping(LIST + "/new")
  ModelAndView openNew() {
    return form(200, "担当者を追加する", null, new Form("", "", false), FormErrors.NONE);
  }

  @PostMapping(LIST + "/new")
  ModelAndView register(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @RequestParam(defaultValue = "") String staffId,
      @RequestParam(defaultValue = "") String name,
      @RequestParam(defaultValue = "") String isAdmin,
      HttpServletRequest request) {
    var form = new Form(staffId, name, isChosen(isAdmin));
    var result =
        members.register(
            identity.actor(),
            InputNormalizer.staffId(staffId),
            InputNormalizer.text(name),
            form.isAdmin());
    if (!result.isDone() && result.refusal().reason().equals(Refusal.INVALID_INPUT)) {
      RequestFacts.refuse(request, result.refusal().reason());
      return form(422, "担当者を追加する", null, form, errorsOf(result.refusal()));
    }
    return showPassword(identity, valueOf(request, result));
  }

  // ---- 変更 ----

  @Screen
  @GetMapping(ONE + "/edit")
  ModelAndView openEdit(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @PathVariable String staffId,
      HttpServletRequest request) {
    var staff = valueOf(request, members.find(identity.actor(), staffId));
    var form = new Form(staff.staffId(), staff.name(), staff.isAdmin());
    return form(200, EDIT_HEADING, staff.version(), form, FormErrors.NONE);
  }

  @PostMapping(ONE + "/edit")
  ModelAndView change(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @PathVariable String staffId,
      @RequestParam(defaultValue = "") String version,
      @RequestParam(defaultValue = "") String name,
      @RequestParam(defaultValue = "") String isAdmin,
      HttpServletRequest request) {
    var readVersion = BasicInfoPages.readVersion(version);
    var form = new Form(staffId, name, isChosen(isAdmin));
    var result =
        members.change(
            identity.actor(), staffId, readVersion, InputNormalizer.text(name), form.isAdmin());
    if (result.isDone()) {
      if (staffId.equals(identity.actor().id()) && !form.isAdmin()) {
        return Pages.redirect(ReturnPath.HOME + "?saved=" + BasicInfoPages.LEFT_ADMIN);
      }
      return BasicInfoPages.afterChange(
          PLACE, pageOf(identity, staffId, request), result.value().isChanged(), staffId);
    }
    var refusal = result.refusal();
    RequestFacts.refuse(request, refusal.reason());
    return switch (refusal.reason()) {
      case Refusal.INVALID_INPUT -> form(422, EDIT_HEADING, readVersion, form, errorsOf(refusal));
      case StaffMembers.LAST_ADMIN ->
          form(
              409,
              EDIT_HEADING,
              readVersion,
              form,
              FormErrors.of("isAdmin", "管理者が 1人だけのため、管理者から外せません。"));
      default -> conflict(request, form, conflictIn(request, refusal));
    };
  }

  private ModelAndView conflict(HttpServletRequest request, Form form, Conflict conflict) {
    var current = (StaffRecord) conflict.currentValue();
    return pages.conflict(
        EDIT_HEADING,
        request.getServletPath(),
        conflict,
        List.of(
            new Difference("name", "氏名", current.name(), InputNormalizer.text(form.name())),
            new Difference(
                "isAdmin", "管理者", adminText(current.isAdmin()), adminText(form.isAdmin()))));
  }

  private static String adminText(boolean isAdmin) {
    return isAdmin ? "はい" : "いいえ";
  }

  // ---- 停止と解除 ----

  @Screen
  @GetMapping(ONE + "/stop")
  ModelAndView openStop(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @PathVariable String staffId,
      HttpServletRequest request) {
    var result = members.checkStoppable(identity.actor(), staffId);
    if (!result.isDone() && result.refusal().reason().equals(StaffMembers.LAST_ADMIN)) {
      return refuseStop(request, staffId, result.refusal());
    }
    var staff = valueOf(request, result);
    if (!staff.isActive()) {
      return Confirmation.refuse(staffId + " は停止しています", List.of(), "すでに停止中です。", LIST).show(409);
    }
    var facts = factsOf(identity, staff, OWN, "次の操作から使えなくなります。");
    return ask(staff, "/stop", "を停止しますか", "を停止する", facts);
  }

  @PostMapping(ONE + "/stop")
  ModelAndView stop(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @PathVariable String staffId,
      @RequestParam(defaultValue = "") String version,
      HttpServletRequest request) {
    var result = members.stop(identity.actor(), staffId, BasicInfoPages.readVersion(version));
    if (result.isDone()) {
      // 自分を停止した後は、管理者として読めない。次の操作で、使えなくなったことを示す。
      var page = staffId.equals(identity.actor().id()) ? 1 : pageOf(identity, staffId, request);
      return BasicInfoPages.afterSave(PLACE, page, BasicInfoPages.STOPPED, staffId);
    }
    var refusal = result.refusal();
    return refusal.reason().equals(StaffMembers.LAST_ADMIN)
        ? refuseStop(request, staffId, refusal)
        : refuseChanged(staffId + " を停止できませんでした", pages.changedText(conflictIn(request, refusal)));
  }

  private static ModelAndView refuseStop(
      HttpServletRequest request, String staffId, Refusal refusal) {
    RequestFacts.refuse(request, refusal.reason());
    return Confirmation.refuse(staffId + " を停止できません", List.of(), "管理者が 1人だけのため停止できません。", LIST)
        .show(409);
  }

  @Screen
  @GetMapping(ONE + "/resume")
  ModelAndView openResume(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @PathVariable String staffId,
      HttpServletRequest request) {
    var staff = valueOf(request, members.find(identity.actor(), staffId));
    if (staff.isActive()) {
      return Confirmation.refuse(staffId + " は使用中です", List.of(), "停止していないため、解除するものがありません。", LIST)
          .show(409);
    }
    var facts = factsOf(identity, staff, OWN, "新しい仮のパスワードが出ます。前のパスワードは使えません。");
    return ask(staff, "/resume", "の停止を解除しますか", "の停止を解除する", facts);
  }

  @PostMapping(ONE + "/resume")
  ModelAndView resume(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @PathVariable String staffId,
      @RequestParam(defaultValue = "") String version,
      HttpServletRequest request) {
    var readVersion = BasicInfoPages.readVersion(version);
    return passwordOrRefusal(
        identity, staffId, request, members.resume(identity.actor(), staffId, readVersion));
  }

  // ---- 仮のパスワード ----

  @Screen
  @GetMapping(ONE + "/temporary-password")
  ModelAndView openTemporaryPassword(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @PathVariable String staffId,
      HttpServletRequest request) {
    var staff = valueOf(request, members.find(identity.actor(), staffId));
    if (!staff.isActive()) {
      return refuseForStopped(request, staffId);
    }
    var facts =
        factsOf(
            identity, staff, "自分のログインも終わります。", "前のパスワードは、すぐに使えなくなります。", "本人からの依頼であることを確かめましたか。");
    return ask(staff, "/temporary-password", "の仮のパスワードを出しますか", "の仮のパスワードを出す", facts);
  }

  @PostMapping(ONE + "/temporary-password")
  ModelAndView issueTemporaryPassword(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @PathVariable String staffId,
      @RequestParam(defaultValue = "") String version,
      HttpServletRequest request) {
    var readVersion = BasicInfoPages.readVersion(version);
    return passwordOrRefusal(
        identity,
        staffId,
        request,
        members.issueTemporaryPassword(identity.actor(), staffId, readVersion));
  }

  private ModelAndView passwordOrRefusal(
      StaffIdentity identity,
      String staffId,
      HttpServletRequest request,
      Result<TemporaryPassword> result) {
    if (result.isDone()) {
      return showPassword(identity, result.value());
    }
    var refusal = result.refusal();
    if (refusal.reason().equals(Accounts.ACCOUNT_STOPPED)) {
      return refuseForStopped(request, staffId);
    }
    var conflict = conflictIn(request, refusal);
    // 自分が先に出していたなら、同じ送信がもう一度届いたとみなす（F20）。
    var text =
        identity.actor().id().equals(conflict.changedBy())
            ? "仮のパスワードは、すでに出しています。見られなかったときは、一覧からもう一度出してください。"
            : pages.changedText(conflict);
    return refuseChanged(staffId + " の仮のパスワードを出せませんでした", text);
  }

  private static ModelAndView refuseForStopped(HttpServletRequest request, String staffId) {
    RequestFacts.refuse(request, Accounts.ACCOUNT_STOPPED);
    return Confirmation.refuse(
            staffId + " の仮のパスワードを出せません", List.of(), "停止中の担当者には出せません。停止を解除すると、仮のパスワードが出ます。", LIST)
        .show(409);
  }

  /** 仮のパスワードを示す、ただ 1 つの画面。場所を移さず、この答えの中だけに入れる（BR11.8）。 */
  private static ModelAndView showPassword(StaffIdentity identity, TemporaryPassword issued) {
    var model = new HashMap<String, Object>();
    model.put("staffId", issued.staffId());
    model.put("password", issued.password().reveal());
    model.put("expiresAt", JapaneseText.dateTime(issued.expiresAt()));
    model.put("isOwn", issued.staffId().equals(identity.actor().id()));
    return Pages.show("staff/temporary-password", model);
  }

  // ---- 共通 ----

  /** 小窓に示すこと。自分自身のときだけ、初めに forSelf を添える。 */
  private static List<String> factsOf(
      StaffIdentity identity, StaffRecord staff, String forSelf, String... effects) {
    var facts = new ArrayList<String>();
    facts.add("担当者ID " + staff.staffId() + " / 氏名 " + staff.name());
    if (staff.staffId().equals(identity.actor().id())) {
      facts.add(forSelf);
    }
    facts.addAll(List.of(effects));
    return facts;
  }

  /**
   * 担当者についての確かめ。
   *
   * @param question 担当者 ID に続けて、見出しにする文
   * @param label 担当者 ID に続けて、実行のボタンに書く文
   */
  private static ModelAndView ask(
      StaffRecord staff, String action, String question, String label, List<String> facts) {
    var staffId = staff.staffId();
    var execution =
        new Execution(LIST + "/" + staffId + action, staffId + " " + label, staff.version());
    return Confirmation.ask(staffId + " " + question, facts, execution, LIST).show(200);
  }

  private static ModelAndView refuseChanged(String heading, String text) {
    return Confirmation.refuse(heading, List.of(), text, LIST).show(409);
  }

  private static ModelAndView form(
      int status, String heading, @Nullable Integer version, Form form, FormErrors errors) {
    var model = new HashMap<String, Object>();
    model.put("heading", heading);
    model.put("version", version);
    model.put("form", form);
    model.put("errors", errors);
    return Pages.show("staff/staff-member-form", status, model);
  }

  private static boolean isChosen(String checkbox) {
    return checkbox.equals("true");
  }

  private static FormErrors errorsOf(Refusal refusal) {
    return new FormErrors(refusal.fieldErrors(), LABELS);
  }

  private int pageOf(StaffIdentity identity, String staffId, HttpServletRequest request) {
    return valueOf(request, members.pageOf(identity.actor(), staffId));
  }

  /** できた結果の値。ないことと、管理者でないことは、決まった失敗の画面にする。 */
  private static <T> T valueOf(HttpServletRequest request, Result<T> result) {
    if (result.isDone()) {
      return result.value();
    }
    refuseOthers(request, result.refusal());
    throw new IllegalStateException("思いがけない断りです: " + result.refusal().reason());
  }

  private static Conflict conflictIn(HttpServletRequest request, Refusal refusal) {
    refuseOthers(request, refusal);
    return BasicInfoPages.conflictIn(request, refusal, Failure.STAFF_NOT_FOUND);
  }

  private static void refuseOthers(HttpServletRequest request, Refusal refusal) {
    RequestFacts.refuse(request, refusal.reason());
    if (refusal.reason().equals(Accounts.ADMIN_ONLY)) {
      // 関門を通った後に、管理者から外された。
      throw new FailureException(Failure.ADMIN_ONLY);
    }
    if (refusal.reason().equals(Refusal.NOT_FOUND)) {
      throw new FailureException(Failure.STAFF_NOT_FOUND);
    }
  }
}
