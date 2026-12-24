package com.bouquet.web;

import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.web.servlet.ModelAndView;

/** 失敗したときや見つからないときの、共通の画面です。データベースを読まずに作ります（reliability-design.md）。 */
public final class Pages {

  /** 問い合わせ番号の名前。ログの設定と、画面のひな形も、この名前を使います。 */
  static final String REQUEST_ID = "requestId";

  private static final String PRODUCTS = "/";

  private Pages() {}

  /** 表示の失敗。もう一度読み込む操作と、問い合わせ番号を出します（BR1.5、NFR10.2）。 */
  public static ModelAndView failure() {
    return problem(
            HttpStatus.INTERNAL_SERVER_ERROR,
            "表示できませんでした",
            "時間をおいて、もう一度お試しください。",
            new Link("", "もう一度読み込む"))
        .addObject(REQUEST_ID, currentRequestId());
  }

  /** 画面ごとの文章を付けた、表示の失敗。見出しと、もう一度読み込む操作は、共通のものと同じです。 */
  public static ModelAndView failure(String text) {
    return problem(HttpStatus.INTERNAL_SERVER_ERROR, "表示できませんでした", text, new Link("", "もう一度読み込む"))
        .addObject(REQUEST_ID, currentRequestId());
  }

  /**
   * ログアウトの失敗。ログインしたままなので、もう一度ログアウトする操作を出します（BR11.1）。
   *
   * @param logoutAddress もう一度送る先
   */
  public static ModelAndView logoutFailure(String logoutAddress) {
    return problem(
            HttpStatus.INTERNAL_SERVER_ERROR,
            "まだログインしています",
            "ログアウトできませんでした。もう一度お試しください。",
            new Link(logoutAddress, "もう一度ログアウトする"))
        .addObject(REQUEST_ID, currentRequestId())
        .addObject("retryByPost", true);
  }

  /** 対象がないとき。ほかの人のものであるときも、同じ画面を出します（BR5.4）。 */
  public static ModelAndView notFound() {
    return problem(
        HttpStatus.NOT_FOUND,
        "ページが見つかりません",
        "アドレスを確かめるか、商品一覧からお探しください。",
        new Link(PRODUCTS, "商品一覧へ"));
  }

  /** CSRF の印が合わないとき（NFR5.5）。 */
  static ModelAndView expired() {
    return problem(
        HttpStatus.FORBIDDEN,
        "この画面からは送れませんでした",
        "画面を開き直して、もう一度お試しください。",
        new Link(PRODUCTS, "商品一覧へ"));
  }

  /** 送られた内容が壊れているか、大きすぎるとき。 */
  static ModelAndView unreadable(HttpStatusCode status) {
    return problem(
        status, "送られた内容を読み取れませんでした", "画面を開き直して、もう一度お試しください。", new Link(PRODUCTS, "商品一覧へ"));
  }

  /** 今の呼び出しの問い合わせ番号です。 */
  static String currentRequestId() {
    return MDC.get(REQUEST_ID);
  }

  private static ModelAndView problem(
      HttpStatusCode status, String heading, String text, Link link) {
    ModelAndView page = new ModelAndView("web/problem");
    page.setStatus(status);
    return page.addObject("heading", heading).addObject("text", text).addObject("link", link);
  }

  /**
   * 次にできることへのリンクです。
   *
   * @param address 移り先。空なら、今の画面を開き直す
   */
  public record Link(String address, String text) {}
}
