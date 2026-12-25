package com.example.bouquet.staffui;

import com.example.bouquet.ordering.application.DeliveryRange;
import com.example.bouquet.ordering.application.OrderChannel;
import com.example.bouquet.ordering.application.OrderCheckResult;
import com.example.bouquet.ordering.application.Ordering;
import com.example.bouquet.ordering.application.PlacementResult;
import com.example.bouquet.ordering.application.Quote;
import com.example.bouquet.productcatalog.application.ListedBouquetView;
import com.example.bouquet.productcatalog.application.ProductCatalog;
import com.example.bouquet.shared.MonotonicClock;
import com.example.bouquet.shared.SubmissionKeys;
import com.example.bouquet.shared.operationlog.OperationLog;
import com.example.bouquet.shared.operationlog.OperationLog.Outcome;
import com.example.bouquet.shared.operationlog.OperationLog.Refusal;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/**
 * S7 電話の注文の入力、確認、入力に戻る操作、受け付け（W46、W47）。入力は画面の欄だけに置き、サーバーに保存しない（SD48）。受注の経路は、送る本文から読まず、ここで phone
 * を渡す（BR39.3、SD47）。
 */
@Controller
class PhoneOrderController {

  private static final String OPEN = "listBouquets";
  private static final String CHECK = "checkOrder";
  private static final String EDIT = "editOrder";
  private static final String PLACE = "placeOrder";
  private static final String CHANNEL = OrderChannel.PHONE.code();

  /** これより長くかかったら、注意の行を残す（OD10。WEB の確定と同じ 10 秒）。 */
  private static final Duration SLOW = Duration.ofSeconds(10);

  /** 「届け日を選び直す」で押されたときの値。ほかの値と値がないときは「入力に戻って直す」とする。 */
  private static final String CHOOSE_DELIVERY_DATE = "chooseDeliveryDate";

  private final ProductCatalog catalog;
  private final Ordering ordering;
  private final PhoneOrderScreen screen;
  private final SubmissionKeys submissionKeys;
  private final PhoneOrderKeyCheck keyCheck;
  private final MonotonicClock monotonic;
  private final OperationLog operationLog;

  PhoneOrderController(
      ProductCatalog catalog,
      Ordering ordering,
      PhoneOrderScreen screen,
      SubmissionKeys submissionKeys,
      PhoneOrderKeyCheck keyCheck,
      MonotonicClock monotonic,
      OperationLog operationLog) {
    this.catalog = catalog;
    this.ordering = ordering;
    this.screen = screen;
    this.submissionKeys = submissionKeys;
    this.keyCheck = keyCheck;
    this.monotonic = monotonic;
    this.operationLog = operationLog;
  }

  /** 開くたびに、新しい注文として印を作る（BR39.2）。読むのは「出す」の花束と届け日の範囲だけ（PD32）。 */
  @GetMapping(StaffAddresses.PHONE_ORDERS_NEW)
  ModelAndView showEntry(@RequestAttribute(StaffScreenAdvice.NOW) OffsetDateTime now) {
    List<ListedBouquetView> bouquets;
    try {
      bouquets = catalog.listListedBouquets();
    } catch (RuntimeException fault) {
      operationLog.fault(OPEN, fault);
      // 0 件とは示さず、欄も置かない（BR39.6）
      return failed(new ModelAndView("staffui/phone-order-entry"), "花束を読み込めませんでした。もう一度お試しください");
    }
    if (bouquets.isEmpty()) {
      return new ModelAndView("staffui/phone-order-entry").addObject("noBouquets", true);
    }
    return screen.entry(
        PhoneOrderForm.empty(submissionKeys.create()), bouquets, ordering.getDeliveryRange(now));
  }

  /** 確認と戻る、受け付けのアドレスを開いたときは、受注一覧に移す（Q6）。 */
  @GetMapping({
    StaffAddresses.PHONE_ORDERS_CHECK,
    StaffAddresses.PHONE_ORDERS_EDIT,
    StaffAddresses.PHONE_ORDERS_PLACE
  })
  ModelAndView toOrders() {
    return SeeOther.to(StaffAddresses.ORDERS);
  }

  /** 「内容を確認する」。花束を選んでいないときも、ほかの欄の誤りを示すために checkOrder を 1 回だけ呼ぶ（BR38.2、PD33）。 */
  @PostMapping(StaffAddresses.PHONE_ORDERS_CHECK)
  ModelAndView checkOrder(
      @RequestParam MultiValueMap<String, String> sent,
      @RequestAttribute(StaffScreenAdvice.NOW) OffsetDateTime now) {
    PhoneOrderForm form = PhoneOrderForm.read(sent);
    keyCheck.require(form, CHECK);
    DeliveryRange range = ordering.getDeliveryRange(now);
    OrderCheckResult result;
    try {
      result = ordering.checkOrder(form.order(), now);
    } catch (RuntimeException fault) {
      operationLog.fault(CHECK, fault);
      return failed(screen.entry(form, listedOrNone(), range), "確認に進めませんでした。もう一度お試しください");
    }
    if (result instanceof OrderCheckResult.Ok ok && form.hasBouquet()) {
      return PhoneOrderScreen.confirmation(form, ok.quote());
    }
    List<ListedBouquetView> bouquets;
    try {
      bouquets = catalog.listListedBouquets();
    } catch (RuntimeException unreadable) {
      // 誤りや断りを示す入力の画面に花束を並べられないときも、確認の故障と同じく入力を残す（BR39.6）
      operationLog.fault(CHECK, unreadable);
      return failed(screen.entry(form, List.of(), range), "確認に進めませんでした。もう一度お試しください");
    }
    return switch (result) {
      case OrderCheckResult.InvalidInput invalid ->
          screen.withErrors(form, bouquets, range, invalid.errors());
      case OrderCheckResult.NotOrderable _ when form.hasBouquet() ->
          conflict(screen.withBouquetToChooseAgain(form, bouquets, range));
      default -> screen.withErrors(form, bouquets, range, List.of());
    };
  }

  /** 確認の画面から、入力と印と選んだ花束を残して入力の画面に戻る（BR39.1）。何も保存しない。 */
  @PostMapping(StaffAddresses.PHONE_ORDERS_EDIT)
  ModelAndView editOrder(
      @RequestParam MultiValueMap<String, String> sent,
      @RequestAttribute(StaffScreenAdvice.NOW) OffsetDateTime now) {
    PhoneOrderForm form = PhoneOrderForm.read(sent);
    keyCheck.require(form, EDIT);
    DeliveryRange range = ordering.getDeliveryRange(now);
    List<ListedBouquetView> bouquets;
    try {
      bouquets = catalog.listListedBouquets();
    } catch (RuntimeException fault) {
      operationLog.fault(EDIT, fault);
      // 受け付けは押していないので、「受け付けは完了していません」とは示さない（BR39.6）
      return failed(
          PhoneOrderScreen.confirmation(form, PhoneOrderForm.quote(sent)),
          "入力の画面を開けませんでした。もう一度お試しください");
    }
    if (bouquets.stream()
        .noneMatch(bouquet -> bouquet.bouquetId().equals(form.order().bouquetId()))) {
      return conflict(screen.withBouquetToChooseAgain(form, bouquets, range));
    }
    ModelAndView entry = screen.returning(form, bouquets, range, List.of());
    return CHOOSE_DELIVERY_DATE.equals(PhoneOrderForm.value(sent, "purpose"))
        ? PhoneOrderScreen.focusingDeliveryDate(entry)
        : entry;
  }

  /**
   * 「この内容で受け付ける」。印の形を確かめてから、経路を phone に決めて受け付ける（BR39.2、BR39.3）。時刻は、この操作で 1 回だけ読んだ値を、受け付けと届け日の範囲に使う。
   */
  @PostMapping(StaffAddresses.PHONE_ORDERS_PLACE)
  ModelAndView placeOrder(
      @RequestParam MultiValueMap<String, String> sent,
      @RequestAttribute(StaffScreenAdvice.NOW) OffsetDateTime now) {
    PhoneOrderForm form = PhoneOrderForm.read(sent);
    keyCheck.requireToPlace(form, PLACE, CHANNEL);
    Quote quote = PhoneOrderForm.quote(sent);
    PlacementResult result;
    long started = monotonic.nanos();
    try {
      result =
          ordering.placeOrder(form.order(), quote, form.submissionKey(), OrderChannel.PHONE, now);
    } catch (RuntimeException fault) {
      operationLog.fault(PLACE, fault, CHANNEL);
      recordIfSlow(started, Outcome.FAULT);
      return failed(
          PhoneOrderScreen.confirmation(form, quote),
          "受け付けは完了していません。受注を送れませんでした。入力した内容は残っています。もう一度お試しください");
    }
    recordIfSlow(started, result);
    return switch (result) {
      case PlacementResult.Placed placed -> placed(placed);
      case PlacementResult.InvalidInput invalid -> invalidInput(form, invalid, now);
      case PlacementResult.NotOrderable _ -> {
        refused(form, Refusal.NOT_ORDERABLE);
        yield answer(
            screen.withBouquetToChooseAgain(
                form, listedOrNone(PLACE), ordering.getDeliveryRange(now)));
      }
      case PlacementResult.DeliveryDateOutOfRange _ -> {
        refused(form, Refusal.DELIVERY_DATE_OUT_OF_RANGE);
        yield PhoneOrderRefusal.deliveryDateOutOfRange(form, quote);
      }
      case PlacementResult.QuoteChanged changed -> {
        refused(form, Refusal.QUOTE_CHANGED);
        yield PhoneOrderRefusal.quoteChanged(form, changed.before(), changed.current());
      }
    };
  }

  /** 受け付けた。S2 に移し、受注番号と、送り直しかどうかだけをアドレスに書く（BR39.4、BR42.3）。 */
  private ModelAndView placed(PlacementResult.Placed placed) {
    operationLog.doneForOrder(
        PLACE, placed.orderNumber(), placed.resent(), placed.differsFromAccepted(), CHANNEL);
    String address =
        StaffAddresses.ORDERS
            + "?order="
            + placed.orderNumber()
            + "&phoneOrder="
            + (placed.resent() ? "resent" : "placed")
            + (placed.resent() && placed.differsFromAccepted() ? "&differs=yes" : "");
    return SeeOther.to(address);
  }

  /** 入力の誤り。誤りを示した入力の画面を、409 の答えの画面として返す。届け日が範囲の外なら、選び直してもらう。 */
  private ModelAndView invalidInput(
      PhoneOrderForm form, PlacementResult.InvalidInput invalid, OffsetDateTime now) {
    return answer(
        screen.returning(
            form, listedOrNone(PLACE), ordering.getDeliveryRange(now), invalid.errors()));
  }

  /** 断りの情報の行。花束の番号は、記録の側で決まった形のときだけ書く。入力の誤りは行を残さない（BR42.1）。 */
  private void refused(PhoneOrderForm form, Refusal refusal) {
    operationLog.refusedForBouquet(PLACE, refusal, form.order().bouquetId(), CHANNEL);
  }

  /** 受け付けの前とあとの単調な時刻の差が 10 秒以上なら、注意の行を残す（OD10、WEB と同じ）。 */
  private void recordIfSlow(long started, PlacementResult result) {
    switch (result) {
      case PlacementResult.Placed placed -> {
        Duration elapsed = elapsedSince(started);
        if (elapsed.compareTo(SLOW) >= 0) {
          operationLog.slowForOrder(PLACE, elapsed, placed.orderNumber(), CHANNEL);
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
      operationLog.slow(PLACE, elapsed, outcome, CHANNEL);
    }
  }

  private Duration elapsedSince(long started) {
    return Duration.ofNanos(monotonic.nanos() - started);
  }

  /** 受け付けの答えで返す入力の画面。409 で、答えの画面の印を付ける（C2 の答えと同じ）。 */
  private static ModelAndView answer(ModelAndView entry) {
    return conflict(entry).addObject("answerScreen", true);
  }

  /** 故障の画面。記録の行と結び付ける番号を示す。 */
  private ModelAndView failed(ModelAndView shown, String message) {
    shown.setStatus(HttpStatus.INTERNAL_SERVER_ERROR);
    return shown.addObject("problem", message).addObject("inquiryNumber", operationLog.currentId());
  }

  private static ModelAndView conflict(ModelAndView shown) {
    shown.setStatus(HttpStatus.CONFLICT);
    return shown;
  }

  /** 確認の故障の画面に並べる「出す」の花束。読めなければ、その故障も記録して並べない。 */
  private List<ListedBouquetView> listedOrNone() {
    return listedOrNone(CHECK);
  }

  /** 並べる「出す」の花束。読めなければ、その故障を操作の名前で記録して並べない。 */
  private List<ListedBouquetView> listedOrNone(String operation) {
    try {
      return catalog.listListedBouquets();
    } catch (RuntimeException unreadable) {
      operationLog.fault(operation, unreadable);
      return List.of();
    }
  }
}
