package com.bouquet.storefront;

import com.bouquet.catalog.BouquetSnapshot;
import com.bouquet.catalog.screen.CatalogScreen;
import com.bouquet.shared.OperatorKind;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.SessionToken;
import com.bouquet.web.AllowedAddresses;
import com.bouquet.web.LoginNotice;
import com.bouquet.web.OpenedScreen;
import com.bouquet.web.Pages;
import com.bouquet.web.ReturnAddresses;
import com.bouquet.web.SessionWatch;
import java.util.Optional;
import java.util.function.Function;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.ModelAndView;

/** 得意先向けの画面に共通の、枠と行き先です。 */
@Configuration(proxyBeanMethods = false)
class StorefrontPages {

  private static final String ORDER_INPUT = "/orders/new?bouquetId={bouquetId}";

  /** 得意先のログインの後に開ける画面です（BR10.6）。 */
  static final ReturnAddresses RETURNS =
      ReturnAddresses.of(
          "/login",
          new ReturnAddresses.Row("GET /", "/"),
          new ReturnAddresses.Row("GET /orders/new", ORDER_INPUT),
          new ReturnAddresses.Row("POST /orders/confirm", ORDER_INPUT),
          new ReturnAddresses.Row("POST /orders", ORDER_INPUT),
          new ReturnAddresses.Row("GET /orders/{orderNumber}", "/orders/{orderNumber}"));

  private final OpenedScreen.Opener screens;
  private final CatalogScreen catalog;

  StorefrontPages(OpenedScreen.Opener screens, CatalogScreen catalog) {
    this.screens = screens;
    this.catalog = catalog;
  }

  @Bean
  static AllowedAddresses storefrontAddresses() {
    return AllowedAddresses.of(
        "GET /",
        "GET /login",
        "POST /login",
        "POST /logout",
        "GET /register",
        "POST /register",
        "GET /orders/new",
        "GET /orders/confirm",
        "POST /orders/confirm",
        "POST /orders",
        "GET /orders/{orderNumber}");
  }

  /** 画面の枠を作ります。 */
  static ModelAndView page(String template, Visitor visitor) {
    return new ModelAndView("storefront/" + template).addObject("visitor", visitor);
  }

  /** ログインしている得意先として、画面を開きます。期限を延ばします（BR10.2）。 */
  Result<Visitor> customer(SessionToken token) {
    return screens
        .open(token)
        .then(opened ->
            opened.operator().kind() == OperatorKind.CUSTOMER
                ? Result.ok(
                    Visitor.customer(
                        opened.operator().name(),
                        SessionWatch.of(opened.expiry(), RETURNS, RETURNS.ofCurrentScreen())))
                : Result.refused(RefusalReason.CUSTOMER_ONLY));
  }

  /** 誰でも見られる画面を開きます。スタッフと、期限が切れた人は、ログインしていない人と同じに扱います。 */
  Result<Visitor> visitor(SessionToken token) {
    if (!token.isPresent()) {
      return Result.ok(Visitor.NOT_LOGGED_IN);
    }
    Result<Visitor> customer = customer(token);
    return customer instanceof Result.Refused ? Result.ok(Visitor.NOT_LOGGED_IN) : customer;
  }

  /** 入力の画面をもう一度出すときの、見ている人です。故障の後は、続けてデータベースを読みません。 */
  Visitor visitorAfter(Result<?> result, SessionToken token) {
    return !(result instanceof Result.Failed)
            && visitor(token) instanceof Result.Ok<Visitor>(Visitor visitor)
        ? visitor
        : Visitor.UNKNOWN;
  }

  /** 販売中の花束から、選んだものを探します（functional-spec.md の WF7）。 */
  Result<BouquetSnapshot> chosenBouquet(BouquetChoice choice) {
    return catalog
        .onSaleBouquets()
        .then(bouquets ->
            bouquets.stream()
                .filter(bouquet -> choice.is(bouquet.bouquetId()))
                .findFirst()
                .map(Result::ok)
                .orElseGet(() -> Result.refused(RefusalReason.NOT_FOUND)));
  }

  /** 成功なら画面を出し、断りと故障なら決まった画面へ進みます（BR5.2）。 */
  static <T> ModelAndView showOr(Result<T> result, Function<T, ModelAndView> show) {
    return switch (result) {
      case Result.Ok<T>(T value) -> show.apply(value);
      case Result.Refused<T> refused -> destinationOf(refused).orElseGet(Pages::failure);
      case Result.Failed<T> _ -> Pages.failure();
    };
  }

  /** 断られたときの行き先です。入力の画面に残るときは空です。 */
  static Optional<ModelAndView> destinationOf(Result<?> result) {
    if (result.refusedFor(RefusalReason.SESSION_EXPIRED)) {
      return Optional.of(toLogin(LoginNotice.EXPIRED));
    }
    if (result.refusedFor(RefusalReason.NOT_LOGGED_IN)
        || result.refusedFor(RefusalReason.CUSTOMER_ONLY)) {
      return Optional.of(toLogin(null));
    }
    return result.refusedFor(RefusalReason.NOT_FOUND)
        ? Optional.of(Pages.notFound())
        : Optional.empty();
  }

  private static ModelAndView toLogin(LoginNotice notice) {
    return redirect(RETURNS.login(RETURNS.ofCurrentScreen(), notice));
  }

  static ModelAndView redirect(String address) {
    return new ModelAndView("redirect:" + address);
  }
}
