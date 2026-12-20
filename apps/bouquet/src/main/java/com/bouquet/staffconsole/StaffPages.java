package com.bouquet.staffconsole;

import com.bouquet.accounts.screen.LoginTicket;
import com.bouquet.shared.OperatorKind;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import com.bouquet.web.FieldErrors;
import com.bouquet.web.FieldTexts;
import com.bouquet.web.LoginNotice;
import com.bouquet.web.OpenedScreen;
import com.bouquet.web.Pages;
import com.bouquet.web.ReturnAddress;
import com.bouquet.web.SessionWatch;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.ModelAndView;

/**
 * スタッフ向けの画面に共通の、枠と行き先です。
 *
 * <p>ここでの役割の確認は、使えない画面を見せないためのものです。読み書きの許可は、業務の部品の入口が確かめます（ADR-006）。
 */
@Component
class StaffPages {

  private final OpenedScreen.Opener screens;
  private final List<MenuItem> menu;

  StaffPages(OpenedScreen.Opener screens, List<MenuItem> menu) {
    this.screens = screens;
    this.menu = menu.stream().sorted(Comparator.comparingInt(MenuItem::order)).toList();
  }

  /** 画面を開き、期限を延ばします（BR10.2）。使えない人は、決まった行き先へ進みます（BR5.2）。 */
  ModelAndView open(
      SessionToken token, String menuAddress, Function<OpenedScreen, ModelAndView> show) {
    return showOr(
        openedByStaff(token),
        null,
        opened ->
            rowOf(menuAddress).allows(opened.operator().roles())
                ? show.apply(opened)
                : unavailable(opened));
  }

  /**
   * 読んだ結果を見せます。
   *
   * @param opened 開いている画面。まだ開いていなければ null
   */
  <T> ModelAndView showOr(Result<T> result, OpenedScreen opened, Function<T, ModelAndView> show) {
    return switch (result) {
      case Result.Ok<T>(T value) -> show.apply(value);
      case Result.Refused<T> _ -> destinationOf(result, opened).orElseGet(Pages::failure);
      case Result.Failed<T> _ -> Pages.failure();
    };
  }

  /**
   * 保存できなかったときの画面を出します。使えない人は決まった行き先へ、ほかは入力を残した画面に知らせを付けます。
   *
   * <p>故障の後は、続けてデータベースを読みません。待つ時間が 10 秒を超えないようにするためです（NFR8.5）。
   *
   * @param texts 画面の欄の並びと、誤りの文章
   * @param form 開いた画面を受け取って、入力の画面を作る。操作者が分からなければ null を渡す
   */
  ModelAndView again(
      Result<?> result,
      SessionToken token,
      FieldTexts texts,
      Function<OpenedScreen, ModelAndView> form) {
    OpenedScreen opened =
        !(result instanceof Result.Failed)
                && openedByStaff(token) instanceof Result.Ok<OpenedScreen>(OpenedScreen found)
            ? found
            : null;
    ModelAndView page =
        destinationOf(result, opened)
            .orElseGet(() -> FieldErrors.show(result, texts, form.apply(opened)));
    // 送信した画面の戻り先は、同じ商品の修正の画面なので、最新の内容を見るリンクにも使う（BR16.1）
    return result.refusedFor(RefusalReason.ALREADY_UPDATED)
        ? page.addObject("latestAddress", StaffMenu.RETURNS.ofCurrentScreen().address())
        : page;
  }

  /** 画面の枠を作ります。 */
  ModelAndView page(String template, String menuAddress, OpenedScreen opened) {
    return frame(template, menuAddress, opened, StaffMenu.RETURNS.ofCurrentScreen());
  }

  /** ログインの直後の画面です。使える最初の画面を開きます（BR6.2）。 */
  ModelAndView firstScreen(LoginTicket ticket) {
    return menuOf(ticket.operator().roles()).stream()
        .findFirst()
        .map(row -> new ModelAndView("redirect:" + row.address()))
        .orElseGet(() -> showOr(openedByStaff(ticket.token()), null, this::unavailable));
  }

  private Result<OpenedScreen> openedByStaff(SessionToken token) {
    return screens
        .open(token)
        .then(opened ->
            opened.operator().kind() == OperatorKind.STAFF
                ? Result.ok(opened)
                : Result.refused(RefusalReason.STAFF_ONLY));
  }

  /** 断られたときの行き先です。入力の画面に残るときは空です。 */
  private Optional<ModelAndView> destinationOf(Result<?> result, OpenedScreen opened) {
    if (result.refusedFor(RefusalReason.SESSION_EXPIRED)) {
      return Optional.of(toLogin(LoginNotice.EXPIRED));
    }
    if (result.refusedFor(RefusalReason.NOT_LOGGED_IN)
        || result.refusedFor(RefusalReason.STAFF_ONLY)) {
      return Optional.of(toLogin(null));
    }
    if (result.refusedFor(RefusalReason.ROLE_MISSING)) {
      return Optional.of(unavailable(opened));
    }
    return result.refusedFor(RefusalReason.NOT_FOUND)
        ? Optional.of(Pages.notFound())
        : Optional.empty();
  }

  /** 役割で使えない画面の代わりに出す S-13 です。元の画面の内容は出しません（BR12.2）。 */
  private ModelAndView unavailable(OpenedScreen opened) {
    ModelAndView page = frame("unavailable", "", opened, ReturnAddress.NONE);
    page.setStatus(HttpStatus.FORBIDDEN);
    return page;
  }

  private ModelAndView frame(
      String template, String menuAddress, OpenedScreen opened, ReturnAddress returnAddress) {
    ModelAndView page =
        new ModelAndView("staff/" + template).addObject("currentAddress", menuAddress);
    if (opened == null) {
      return page.addObject("menu", List.of());
    }
    return page.addObject("operatorName", opened.operator().name())
        .addObject("menu", menuOf(opened.operator().roles()))
        .addObject("watch", SessionWatch.of(opened.expiry(), StaffMenu.RETURNS, returnAddress));
  }

  private static ModelAndView toLogin(LoginNotice notice) {
    return new ModelAndView(
        "redirect:" + StaffMenu.RETURNS.login(StaffMenu.RETURNS.ofCurrentScreen(), notice));
  }

  /** 役割で使える画面だけのメニューです（BR12.1）。 */
  private List<MenuItem> menuOf(Set<Role> roles) {
    return menu.stream().filter(row -> row.allows(roles)).toList();
  }

  private MenuItem rowOf(String address) {
    return menu.stream()
        .filter(row -> row.address().equals(address))
        .findFirst()
        .orElseGet(() -> new MenuItem("", "", address, Set.of(), 0));
  }
}
