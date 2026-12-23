package com.bouquet.storefront;

import static com.bouquet.storefront.StorefrontPages.destinationOf;
import static com.bouquet.storefront.StorefrontPages.page;
import static com.bouquet.storefront.StorefrontPages.redirect;
import static com.bouquet.storefront.StorefrontPages.showOr;

import com.bouquet.catalog.BouquetSnapshot;
import com.bouquet.ordering.screen.OrderEntry;
import com.bouquet.ordering.screen.OrderNumber;
import com.bouquet.ordering.screen.OrderingScreen;
import com.bouquet.ordering.screen.PlacedOrder;
import com.bouquet.ordering.screen.SubmissionKey;
import com.bouquet.shared.DeliveryWindow;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.SessionToken;
import com.bouquet.web.Alert;
import com.bouquet.web.DisplayText;
import com.bouquet.web.FieldErrors;
import com.bouquet.web.FormInput;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import org.springframework.stereotype.Controller;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/**
 * 注文の入力（S-02a）、確認（S-02b）、完了（S-02c）です。
 *
 * <p>入力した内容は個人情報を含むので、アドレスには入れず、確認の画面の隠れた欄で渡します（BR1.4）。
 */
@Controller
class OrderController {

  private static final String INPUT = "order-input";
  private static final String CONFIRMATION = "order-confirmation";

  /** 画面に出す花束の名前と価格。見せるためだけに使い、受注には使いません（BR4.6）。 */
  private static final String SHOWN_BOUQUET = "shownBouquet";

  private static final String SUBMISSION_KEY = "submissionKey";

  private final StorefrontPages pages;
  private final OrderingScreen ordering;
  private final DisplayText displayText;

  OrderController(StorefrontPages pages, OrderingScreen ordering, DisplayText displayText) {
    this.pages = pages;
    this.ordering = ordering;
    this.displayText = displayText;
  }

  @GetMapping("/orders/new")
  ModelAndView input(SessionToken token, @RequestParam MultiValueMap<String, String> query) {
    BouquetChoice choice = BouquetChoice.in(FormInput.of(query));
    return showOr(
        pages.customer(token),
        visitor ->
            choice.isPresent()
                ? showOr(
                    pages.chosenBouquet(choice).then(bouquet -> withWindow(token, choice, bouquet)),
                    shown ->
                        form(INPUT, visitor, FormInput.empty(), choice, textOf(shown.bouquet()))
                            .addObject("window", shown.window()))
                : redirect(choice.orderAddress()));
  }

  /** 入力を送らずに確認の画面を開いたときは、入力の画面へ移します。 */
  @GetMapping("/orders/confirm")
  ModelAndView confirmationWithoutInput(@RequestParam MultiValueMap<String, String> query) {
    return redirect(BouquetChoice.in(FormInput.of(query)).orderAddress());
  }

  @PostMapping("/orders/confirm")
  ModelAndView confirm(SessionToken token, @RequestParam MultiValueMap<String, String> values) {
    FormInput form = FormInput.of(values);
    BouquetChoice choice = BouquetChoice.in(form);
    Result<Confirmation> result =
        ordering
            .checkInput(token, entryIn(form))
            .then(_ -> pages.chosenBouquet(choice))
            .then(bouquet ->
                ordering
                    .issueSubmissionKey(token)
                    .map(key -> new Confirmation(textOf(bouquet), key)));
    if (result instanceof Result.Ok<Confirmation>(Confirmation confirmation)) {
      return confirmation(
          pages.visitorAfter(result, token), form, confirmation.shown(), confirmation.key());
    }
    return destinationOf(result).orElseGet(() -> inputAgain(result, token, form));
  }

  @PostMapping("/orders")
  ModelAndView place(SessionToken token, @RequestParam MultiValueMap<String, String> values) {
    FormInput form = FormInput.of(values);
    Result<PlacedOrder> result =
        ordering.placeWebOrder(token, form.get(SUBMISSION_KEY), entryIn(form));
    return switch (result) {
      case Result.Ok<PlacedOrder>(PlacedOrder placed) ->
          redirect("/orders/" + placed.orderNumber().display());
      // 確認の画面に残り、同じ番号でもう一度確定できます
      case Result.Failed<PlacedOrder> _ ->
          Alert.of(result).addTo(sameConfirmation(Visitor.UNKNOWN, form));
      case Result.Refused<PlacedOrder> _ when result.refusedFor(RefusalReason.BOUQUET_STOPPED) ->
          Alert.of(result)
              .addTo(sameConfirmation(pages.visitorAfter(result, token), form))
              .addObject("stopped", true);
      case Result.Refused<PlacedOrder> _ ->
          destinationOf(result).orElseGet(() -> inputAgain(result, token, form));
    };
  }

  @GetMapping("/orders/{orderNumber}")
  ModelAndView done(SessionToken token, @PathVariable String orderNumber) {
    return showOr(
        OrderNumber.parse(orderNumber)
            .map(number -> ordering.ownOrder(token, number))
            .orElseGet(() -> Result.refused(RefusalReason.NOT_FOUND)),
        order ->
            showOr(
                pages.customer(token),
                visitor -> page("order-done", visitor).addObject("order", order)));
  }

  private ModelAndView inputAgain(Result<?> result, SessionToken token, FormInput form) {
    BouquetChoice choice = BouquetChoice.in(form);
    ModelAndView page =
        form(INPUT, pages.visitorAfter(result, token), form, choice, form.get(SHOWN_BOUQUET));
    // 故障の後は、続けてデータベースを読みません
    if (!(result instanceof Result.Failed)
        && choice.isPresent()
        && ordering.deliveryWindow(token, Long.parseLong(choice.bouquetId()))
            instanceof Result.Ok<DeliveryWindow>(DeliveryWindow window)) {
      page.addObject("window", window);
    }
    return FieldErrors.show(result, OrderField.TEXTS, page);
  }

  private Result<ShownBouquet> withWindow(
      SessionToken token, BouquetChoice choice, BouquetSnapshot bouquet) {
    return ordering
        .deliveryWindow(token, Long.parseLong(choice.bouquetId()))
        .map(window -> new ShownBouquet(bouquet, window));
  }

  /** 確定できなかったときの確認の画面です。送られた内容だけで作り直し、商品は読みません（NFR5.19）。 */
  private ModelAndView sameConfirmation(Visitor visitor, FormInput form) {
    return confirmation(
        visitor, form, form.get(SHOWN_BOUQUET), new SubmissionKey(form.get(SUBMISSION_KEY)));
  }

  private ModelAndView confirmation(
      Visitor visitor, FormInput form, String shownBouquet, SubmissionKey key) {
    return form(CONFIRMATION, visitor, form, BouquetChoice.in(form), shownBouquet)
        .addObject("deliveryDate", deliveryDateText(form.get("deliveryDate")))
        .addObject(SUBMISSION_KEY, key.value());
  }

  private static ModelAndView form(
      String template, Visitor visitor, FormInput form, BouquetChoice choice, String shown) {
    return page(template, visitor)
        .addObject("form", form)
        .addObject("choice", choice)
        .addObject(SHOWN_BOUQUET, shown);
  }

  private String textOf(BouquetSnapshot bouquet) {
    return bouquet.name() + "　" + displayText.price(bouquet.price());
  }

  /** 故障の後にもう一度出すときは、まだ確かめていない文字のこともあるので、日付でなければそのまま出します。 */
  private String deliveryDateText(String entered) {
    try {
      return displayText.customerDate(LocalDate.parse(entered.strip()));
    } catch (DateTimeParseException _) {
      return entered;
    }
  }

  private static OrderEntry entryIn(FormInput form) {
    return new OrderEntry(
        form.get("bouquetId"),
        form.get("deliveryDate"),
        form.get("recipientName"),
        form.get("recipientAddress"),
        form.get("recipientPhone"),
        form.get("message"));
  }

  /** 入力の画面に出す、花束と選べる届け日の範囲です。 */
  private record ShownBouquet(BouquetSnapshot bouquet, DeliveryWindow window) {}

  /** 確認の画面に要る、花束の名前と価格、確定用の番号です。 */
  private record Confirmation(String shown, SubmissionKey key) {}
}
