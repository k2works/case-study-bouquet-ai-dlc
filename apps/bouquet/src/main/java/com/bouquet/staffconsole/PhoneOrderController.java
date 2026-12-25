package com.bouquet.staffconsole;

import static com.bouquet.staffconsole.StaffMenu.ORDERS;
import static com.bouquet.staffconsole.StaffMenu.PHONE_ORDER;

import com.bouquet.catalog.BouquetSnapshot;
import com.bouquet.catalog.screen.CatalogScreen;
import com.bouquet.ordering.screen.OrderEntry;
import com.bouquet.ordering.screen.OrderingScreen;
import com.bouquet.ordering.screen.PhoneOrderEntry;
import com.bouquet.ordering.screen.PlacedOrder;
import com.bouquet.ordering.screen.SubmissionKey;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.SessionToken;
import com.bouquet.web.FormInput;
import com.bouquet.web.OneTimeNotice;
import com.bouquet.web.OpenedScreen;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import org.springframework.stereotype.Controller;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/**
 * 電話注文の代行登録（S-12）です。入力を集めて入口を呼び、結果を画面にするだけで、業務の決まりは持ちません（BR38）。
 *
 * <p>入力した内容は個人情報を含むので、アドレスには入れません。
 */
@Controller
class PhoneOrderController {

  private static final String TEMPLATE = "phone-order";
  private static final String SUBMISSION_KEY = "submissionKey";

  private final StaffPages pages;
  private final OrderingScreen ordering;
  private final CatalogScreen catalog;
  private final OneTimeNotice notices;

  PhoneOrderController(
      StaffPages pages, OrderingScreen ordering, CatalogScreen catalog, OneTimeNotice notices) {
    this.pages = pages;
    this.ordering = ordering;
    this.catalog = catalog;
    this.notices = notices;
  }

  /** 空の入力欄を出します。開くたびに、確定用の番号を発行します（BR38.5）。 */
  @GetMapping(PHONE_ORDER)
  ModelAndView open(SessionToken token) {
    return pages.open(
        token,
        ORDERS,
        opened ->
            pages.showOr(
                ordering
                    .issuePhoneSubmissionKey(token)
                    .then(key ->
                        catalog.onSaleBouquets().map(bouquets -> new Opening(key, bouquets))),
                opened,
                opening ->
                    form(opened, FormInput.empty(), opening.key().value(), opening.bouquets())
                        .addObject("noBouquets", opening.bouquets().isEmpty())));
  }

  /** 登録します。通れば、その注文番号の受注の詳細を開きます（BR38.7）。 */
  @PostMapping(PHONE_ORDER)
  ModelAndView place(
      SessionToken token,
      @RequestParam MultiValueMap<String, String> values,
      HttpServletResponse response) {
    FormInput input = FormInput.of(values);
    Result<PlacedOrder> result =
        ordering.placePhoneOrder(token, input.get(SUBMISSION_KEY), entryIn(input));
    if (result instanceof Result.Ok<PlacedOrder>(PlacedOrder placed)) {
      String number = placed.orderNumber().display();
      if (!placed.created()) {
        notices.put(response, ORDERS, StaffNotices.ALREADY_PLACED + number);
      }
      return new ModelAndView("redirect:" + ORDERS + "/" + number);
    }
    return pages.again(
        result,
        token,
        PhoneField.TEXTS,
        opened -> {
          boolean failed = result instanceof Result.Failed;
          return form(opened, input, input.get(SUBMISSION_KEY), failed ? List.of() : onSale())
              .addObject("stopped", result.refusedFor(RefusalReason.BOUQUET_STOPPED))
              .addObject("keepChoice", failed && !input.get("bouquetId").isBlank());
        });
  }

  /** 画面を出し直すときの、販売中の花束です。読めなければ空です。 */
  private List<BouquetSnapshot> onSale() {
    return catalog.onSaleBouquets() instanceof Result.Ok<List<BouquetSnapshot>>(var found)
        ? found
        : List.of();
  }

  private ModelAndView form(
      OpenedScreen opened, FormInput input, String key, List<BouquetSnapshot> bouquets) {
    return pages
        .page(TEMPLATE, ORDERS, opened)
        .addObject("form", input)
        .addObject(SUBMISSION_KEY, key)
        .addObject("bouquets", bouquets)
        .addObject("noBouquets", false);
  }

  private static OrderEntry orderIn(FormInput input) {
    return new OrderEntry(
        input.get("bouquetId"),
        input.get("deliveryDate"),
        input.get("recipientName"),
        input.get("recipientAddress"),
        input.get("recipientPhone"),
        input.get("message"));
  }

  private static PhoneOrderEntry entryIn(FormInput input) {
    return new PhoneOrderEntry(
        input.get("orderer.name"), input.get("orderer.phone"), orderIn(input));
  }

  /** 開いたときに読んだ、確定用の番号と、販売中の花束です。 */
  private record Opening(SubmissionKey key, List<BouquetSnapshot> bouquets) {}
}
