package com.example.bouquet.storefrontui;

import com.example.bouquet.ordering.application.DeliveryRange;
import com.example.bouquet.ordering.application.OrderChannel;
import com.example.bouquet.ordering.application.Ordering;
import com.example.bouquet.ordering.application.PlacementResult;
import com.example.bouquet.ordering.application.Quote;
import com.example.bouquet.shared.JapanClock;
import com.example.bouquet.shared.MonotonicClock;
import com.example.bouquet.shared.operationlog.OperationLog;
import com.example.bouquet.shared.operationlog.OperationLog.Outcome;
import com.example.bouquet.shared.operationlog.OperationLog.Refusal;
import java.time.Duration;
import java.time.OffsetDateTime;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.view.RedirectView;

/** 注文の確定と、C4 注文の完了。C4 は、確定の操作への返事としてだけ示す（NFR8.2）。断りは、答えごとの画面で示す（W31）。 */
@Controller
class OrderPlacementController {

  static final String OPERATION = "placeOrder";

  /** 記録の行に書く経路。C3 から確定した受注は、いつも web（BR42.1、OD17）。 */
  private static final String CHANNEL = OrderChannel.WEB.code();

  /** これより長くかかったら、注意の行を残す（OD10）。 */
  private static final Duration SLOW = Duration.ofSeconds(10);

  private final Ordering ordering;
  private final EntryScreen entryScreen;
  private final SubmissionKeyCheck keyCheck;
  private final JapanClock clock;
  private final MonotonicClock monotonic;
  private final OperationLog operationLog;
  private final String shopContact;

  OrderPlacementController(
      Ordering ordering,
      EntryScreen entryScreen,
      SubmissionKeyCheck keyCheck,
      JapanClock clock,
      MonotonicClock monotonic,
      OperationLog operationLog,
      @Value("${bouquet.shop-contact}") String shopContact) {
    this.ordering = ordering;
    this.entryScreen = entryScreen;
    this.keyCheck = keyCheck;
    this.clock = clock;
    this.monotonic = monotonic;
    this.operationLog = operationLog;
    this.shopContact = shopContact;
  }

  /** 操作のアドレスを開いたときは、C1 に移す。開き直しても、ほかの人が開いても、注文は見えない。 */
  @GetMapping({StorefrontAddresses.CONFIRM, StorefrontAddresses.PLACE, StorefrontAddresses.EDIT})
  ModelAndView leaveOperationAddress() {
    RedirectView view = new RedirectView(StorefrontAddresses.BOUQUETS);
    view.setStatusCode(HttpStatus.SEE_OTHER);
    return new ModelAndView(view);
  }

  @PostMapping(StorefrontAddresses.PLACE)
  ModelAndView placeOrder(@RequestParam MultiValueMap<String, String> sent) {
    OrderForm form = OrderForm.read(sent);
    keyCheck.requireToPlace(form, CHANNEL);
    Quote quote = SentQuote.read(sent);
    // 時計は 1 回だけ読み、確定と届け日の範囲に同じ値を使う（RD39、U1 の BR9.3）
    OffsetDateTime now = clock.now();
    PlacementResult result;
    long started = monotonic.nanos();
    try {
      result =
          ordering.placeOrder(form.order(), quote, form.submissionKey(), OrderChannel.WEB, now);
    } catch (RuntimeException fault) {
      operationLog.fault(OPERATION, fault, CHANNEL);
      recordIfSlow(started, Outcome.FAULT);
      return OrderEntryController.problem(
              ConfirmationScreen.of(form, quote),
              HttpStatus.INTERNAL_SERVER_ERROR,
              "注文は完了していません。注文を送れませんでした。入力した内容は残っています。もう一度お試しください")
          .addObject("inquiryNumber", operationLog.currentId());
    }
    recordIfSlow(started, result);
    return switch (result) {
      case PlacementResult.Placed placed -> completed(placed);
      case PlacementResult.InvalidInput invalid -> invalidInput(form, quote, invalid, now);
      case PlacementResult.NotOrderable _ -> {
        refused(form, Refusal.NOT_ORDERABLE);
        yield RefusalScreen.notOrderable(form, quote);
      }
      case PlacementResult.DeliveryDateOutOfRange _ -> {
        refused(form, Refusal.DELIVERY_DATE_OUT_OF_RANGE);
        yield RefusalScreen.deliveryDateOutOfRange(form, quote);
      }
      case PlacementResult.QuoteChanged changed -> {
        refused(form, Refusal.QUOTE_CHANGED);
        yield RefusalScreen.quoteChanged(form, changed.before(), changed.current());
      }
    };
  }

  /** 断りの情報の行。花束の番号は、記録の側で決まった形のときだけ書く（OD9、SD28）。入力の誤りは行を残さない。 */
  private void refused(OrderForm form, Refusal refusal) {
    operationLog.refusedForBouquet(OPERATION, refusal, form.order().bouquetId(), CHANNEL);
  }

  /** 確定の前とあとの単調な時刻の差が 10 秒以上なら、注意の行を残す（OD10）。 */
  private void recordIfSlow(long started, PlacementResult result) {
    switch (result) {
      case PlacementResult.Placed placed -> {
        Duration elapsed = elapsedSince(started);
        if (elapsed.compareTo(SLOW) >= 0) {
          operationLog.slowForOrder(OPERATION, elapsed, placed.orderNumber(), CHANNEL);
        }
      }
      case PlacementResult.InvalidInput _ -> recordIfSlow(started, Outcome.INVALID_INPUT);
      case PlacementResult.NotOrderable _ -> recordIfSlow(started, Outcome.NOT_ORDERABLE);
      case PlacementResult.DeliveryDateOutOfRange _ ->
          recordIfSlow(started, Outcome.DELIVERY_DATE_OUT_OF_RANGE);
      case PlacementResult.QuoteChanged _ -> recordIfSlow(started, Outcome.QUOTE_CHANGED);
    }
  }

  private void recordIfSlow(long started, Outcome outcome) {
    Duration elapsed = elapsedSince(started);
    if (elapsed.compareTo(SLOW) >= 0) {
      operationLog.slow(OPERATION, elapsed, outcome, CHANNEL);
    }
  }

  private Duration elapsedSince(long started) {
    return Duration.ofNanos(monotonic.nanos() - started);
  }

  private ModelAndView completed(PlacementResult.Placed placed) {
    operationLog.doneForOrder(
        OPERATION, placed.orderNumber(), placed.resent(), placed.differsFromAccepted(), CHANNEL);
    return new ModelAndView("storefrontui/order-completion")
        .addObject("placed", placed)
        .addObject("deliveryDate", DeliveryDates.label(placed.deliveryDate()))
        .addObject("shopContact", shopContact);
  }

  /**
   * 入力の誤り。誤りを示した C2 を、409 の答えの画面として返す。CT4 の答えには届け日の範囲の外が入らないので、同じ now
   * で範囲を確かめ、外なら届け日を選び直してもらう（BR24.6）。
   */
  private ModelAndView invalidInput(
      OrderForm form, Quote quote, PlacementResult.InvalidInput invalid, OffsetDateTime now) {
    DeliveryRange range = ordering.getDeliveryRange(now);
    EntryScreen.Shown bouquet = new EntryScreen.Shown(quote.bouquetName(), quote.price());
    ModelAndView screen = entryScreen.returning(form, bouquet, range, invalid.errors());
    screen.setStatus(HttpStatus.CONFLICT);
    return screen.addObject("answerScreen", true);
  }
}
