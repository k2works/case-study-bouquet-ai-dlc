package com.example.bouquet.storefrontui;

import com.example.bouquet.ordering.application.OrderChannel;
import com.example.bouquet.ordering.application.Ordering;
import com.example.bouquet.ordering.application.PlacementResult;
import com.example.bouquet.ordering.application.Quote;
import com.example.bouquet.shared.JapanClock;
import com.example.bouquet.shared.operationlog.OperationLog;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.view.RedirectView;

/** 注文の確定と、C4 注文の完了。C4 は、確定の操作への返事としてだけ示す（NFR8.2）。 */
@Controller
class OrderPlacementController {

  private static final String OPERATION = "placeOrder";

  private final Ordering ordering;
  private final SubmissionKeyCheck keyCheck;
  private final JapanClock clock;
  private final OperationLog operationLog;
  private final String shopContact;

  OrderPlacementController(
      Ordering ordering,
      SubmissionKeyCheck keyCheck,
      JapanClock clock,
      OperationLog operationLog,
      @Value("${bouquet.shop-contact}") String shopContact) {
    this.ordering = ordering;
    this.keyCheck = keyCheck;
    this.clock = clock;
    this.operationLog = operationLog;
    this.shopContact = shopContact;
  }

  /** 操作のアドレスを開いたときは、C1 に移す。開き直しても、ほかの人が開いても、注文は見えない。 */
  @GetMapping({StorefrontAddresses.CONFIRM, StorefrontAddresses.PLACE})
  ModelAndView leaveOperationAddress() {
    RedirectView view = new RedirectView(StorefrontAddresses.BOUQUETS);
    view.setStatusCode(HttpStatus.SEE_OTHER);
    return new ModelAndView(view);
  }

  @PostMapping(StorefrontAddresses.PLACE)
  ModelAndView placeOrder(@RequestParam MultiValueMap<String, String> sent) {
    OrderForm form = OrderForm.read(sent);
    keyCheck.require(form, OPERATION);
    Quote quote = SentQuote.read(sent);
    PlacementResult result;
    try {
      result =
          ordering.placeOrder(
              form.order(), quote, form.submissionKey(), OrderChannel.WEB, clock.now());
    } catch (RuntimeException fault) {
      operationLog.fault(OPERATION, fault);
      ModelAndView screen = ConfirmationScreen.of(form, quote);
      screen.setStatus(HttpStatus.INTERNAL_SERVER_ERROR);
      return screen
          .addObject("problem", "注文は完了していません。もう一度お試しください")
          .addObject("inquiryNumber", operationLog.currentId());
    }
    return switch (result) {
      case PlacementResult.Placed placed -> completed(placed);
      case PlacementResult.InvalidInput _ -> refused(form, quote, "必ず入れる欄が空です");
      case PlacementResult.NotOrderable _ -> refused(form, quote, "この花束は、いま注文できません");
      case PlacementResult.DeliveryDateOutOfRange _ -> refused(form, quote, "選んだ届け日は、いまは選べません");
      case PlacementResult.QuoteChanged _ -> refused(form, quote, "確認している間に、花束の内容が変わりました");
    };
  }

  private ModelAndView completed(PlacementResult.Placed placed) {
    operationLog.doneForOrder(OPERATION, placed.orderNumber());
    return new ModelAndView("storefrontui/order-completion")
        .addObject("placed", placed)
        .addObject("deliveryDate", DeliveryDates.label(placed.deliveryDate()))
        .addObject("shopContact", shopContact);
  }

  /** 受注を作らなかった。同じ内容ではもう一度確定できないので、花束を選び直してもらう（RD5）。 */
  private static ModelAndView refused(OrderForm form, Quote quote, String reason) {
    ModelAndView screen = ConfirmationScreen.of(form, quote);
    screen.setStatus(HttpStatus.CONFLICT);
    return screen.addObject("refusal", reason);
  }
}
