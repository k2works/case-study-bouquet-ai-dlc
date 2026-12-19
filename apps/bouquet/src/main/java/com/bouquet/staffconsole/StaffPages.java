package com.bouquet.staffconsole;

import com.bouquet.accounts.screen.AccountsScreen;
import com.bouquet.accounts.screen.OperatorView;
import com.bouquet.shared.OperatorKind;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.SessionToken;
import com.bouquet.web.Alert;
import com.bouquet.web.Pages;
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

  private final AccountsScreen accounts;
  private final List<MenuItem> menu;

  StaffPages(AccountsScreen accounts, List<MenuItem> menu) {
    this.accounts = accounts;
    this.menu = menu.stream().sorted(Comparator.comparingInt(MenuItem::order)).toList();
  }

  /** 画面を開きます。使えない人は、決まった行き先へ進みます（BR5.2）。 */
  ModelAndView open(
      SessionToken token, String menuAddress, Function<OperatorView, ModelAndView> show) {
    return switch (accounts.currentOperator(token)) {
      case Result.Failed<OperatorView> _ -> Pages.failure();
      case Result.Ok<OperatorView>(OperatorView operator)
          when operator.kind() == OperatorKind.STAFF ->
          rowOf(menuAddress).allows(operator.roles())
              ? show.apply(operator)
              : unavailable(operator);
      case Result.Ok<OperatorView> _, Result.Refused<OperatorView> _ -> toLogin();
    };
  }

  /** 読んだ結果を見せます。 */
  <T> ModelAndView showOr(Result<T> result, OperatorView operator, Function<T, ModelAndView> show) {
    return switch (result) {
      case Result.Ok<T>(T value) -> show.apply(value);
      case Result.Refused<T> _ -> destinationOf(result, operator).orElseGet(Pages::failure);
      case Result.Failed<T> _ -> Pages.failure();
    };
  }

  /**
   * 保存できなかったときの画面を出します。使えない人は決まった行き先へ、ほかは入力を残した画面に知らせを付けます。
   *
   * <p>故障の後は、続けてデータベースを読みません。待つ時間が 10 秒を超えないようにするためです（NFR8.5）。
   *
   * @param form 操作者を受け取って、入力の画面を作る。操作者が分からなければ null を渡す
   */
  ModelAndView again(
      Result<?> result, SessionToken token, Function<OperatorView, ModelAndView> form) {
    OperatorView operator =
        !(result instanceof Result.Failed)
                && accounts.currentOperator(token)
                    instanceof Result.Ok<OperatorView>(OperatorView found)
            ? found
            : null;
    return destinationOf(result, operator)
        .orElseGet(() -> Alert.of(result).addTo(form.apply(operator)));
  }

  /** 画面の枠を作ります。 */
  ModelAndView page(String template, String menuAddress, OperatorView operator) {
    return new ModelAndView("staff/" + template)
        .addObject("operatorName", operator == null ? null : operator.name())
        .addObject("menu", menu)
        .addObject("currentAddress", menuAddress);
  }

  /** ログインの直後の画面です。使える最初の画面を開きます（BR6.2）。 */
  ModelAndView firstScreen(OperatorView operator) {
    return menu.stream()
        .filter(row -> row.allows(operator.roles()))
        .findFirst()
        .map(row -> new ModelAndView("redirect:" + row.address()))
        .orElseGet(() -> unavailable(operator));
  }

  /** 断られたときの行き先です。入力の画面に残るときは空です。 */
  private Optional<ModelAndView> destinationOf(Result<?> result, OperatorView operator) {
    if (result.refusedFor(RefusalReason.NOT_LOGGED_IN)
        || result.refusedFor(RefusalReason.STAFF_ONLY)) {
      return Optional.of(toLogin());
    }
    return result.refusedFor(RefusalReason.ROLE_MISSING)
        ? Optional.of(unavailable(operator))
        : Optional.empty();
  }

  private ModelAndView unavailable(OperatorView operator) {
    ModelAndView page = page("unavailable", "", operator);
    page.setStatus(HttpStatus.FORBIDDEN);
    return page;
  }

  private static ModelAndView toLogin() {
    return new ModelAndView("redirect:/staff/login");
  }

  private MenuItem rowOf(String address) {
    return menu.stream()
        .filter(row -> row.address().equals(address))
        .findFirst()
        .orElseGet(() -> new MenuItem("", "", address, Set.of(), 0));
  }
}
