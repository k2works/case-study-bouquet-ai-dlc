package com.example.bouquet.staffui;

import com.example.bouquet.ordering.application.CancelOutcome;
import com.example.bouquet.ordering.application.OrderNumbers;
import com.example.bouquet.ordering.application.Ordering;
import com.example.bouquet.shared.MonotonicClock;
import com.example.bouquet.shared.operationlog.OperationLog;
import com.example.bouquet.shared.operationlog.OperationLog.CancelResult;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Controller;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/** S2 の受注の取り消し（W50、W51、SD50、SD52、RD67、OD20、OD22）。画面の組み立ては OrderDeskScreen が行う（LC27）。 */
@Controller
class OrderCancelController {

  private static final String OPERATION = "cancelOrder";

  /** この時間以上かかったら、注意の行を書く（OD22。確定の SLOW と同じ値）。 */
  private static final Duration SLOW = Duration.ofSeconds(10);

  /** 受注番号を読めないときに、記録に渡す値。決まった形でないので、記録には unreadable と書かれる。 */
  private static final String UNREADABLE = "unreadable";

  private final OrderDeskScreen screen;
  private final Ordering ordering;
  private final OperationLog operationLog;
  private final MonotonicClock monotonic;

  OrderCancelController(
      OrderDeskScreen screen,
      Ordering ordering,
      OperationLog operationLog,
      MonotonicClock monotonic) {
    this.screen = screen;
    this.ordering = ordering;
    this.operationLog = operationLog;
    this.monotonic = monotonic;
  }

  /** 「この受注を取り消す」。取り消せるかを確かめ、取り消せるなら確認の窓を開く。何も変えず、記録もしない（BR45.3、BR45.4）。 */
  @PostMapping(StaffAddresses.ORDERS_CANCEL_CHECK)
  ModelAndView check(
      @RequestAttribute(StaffScreenAdvice.NOW) OffsetDateTime now,
      @RequestParam MultiValueMap<String, String> form) {
    return orderNumber(form).isPresent() ? screen.check(now, form) : screen.unreadable(now, form);
  }

  /**
   * 確認の窓の「はい、取り消す」（W51、BR43.3、BR45.5、BR45.6）。答えは 303 で S2 に移して示す。故障のときは移らずに、同じ要求で S2
   * を読み直して示す（RD67）。時計は 1 回だけ読む。
   */
  @PostMapping(StaffAddresses.ORDERS_CANCEL)
  ModelAndView cancel(
      @RequestAttribute(StaffScreenAdvice.NOW) OffsetDateTime now,
      @RequestParam MultiValueMap<String, String> form) {
    Optional<String> number = orderNumber(form);
    if (number.isEmpty()) {
      operationLog.refusedForOrder(OPERATION, CancelResult.NOT_FOUND, UNREADABLE);
      return screen.unreadable(now, form);
    }
    long started = monotonic.nanos();
    CancelOutcome outcome;
    try {
      outcome = ordering.cancelOrder(number.get(), now);
    } catch (RuntimeException fault) {
      operationLog.fault(OPERATION, fault);
      recordIfSlow(started, CancelResult.FAULT, number.get());
      return screen.cancelFailed(now, form, operationLog.currentId());
    }
    Answer answer = Answer.of(outcome);
    if (answer.result() == CancelResult.CANCELLED) {
      operationLog.doneForCancel(OPERATION, outcome.orderNumber());
    } else {
      operationLog.refusedForOrder(OPERATION, answer.result(), outcome.orderNumber());
    }
    recordIfSlow(started, answer.result(), outcome.orderNumber());
    return SeeOther.to(addressAfter(form, outcome.orderNumber(), answer.value()));
  }

  /** 2 つのアドレスの GET は、何も読まずに受注一覧に移す（RD67）。 */
  @GetMapping({StaffAddresses.ORDERS_CANCEL_CHECK, StaffAddresses.ORDERS_CANCEL})
  ModelAndView backToOrders() {
    return SeeOther.to(StaffAddresses.ORDERS);
  }

  /** 受注番号。値がちょうど 1 つで、決まった形のときだけ使う（SD50）。 */
  static Optional<String> orderNumber(MultiValueMap<String, String> form) {
    List<String> values = form.getOrDefault(PhoneOrderNotice.ORDER, List.of());
    return values.size() == 1 && OrderNumbers.isWellFormed(values.getFirst())
        ? Optional.of(values.getFirst())
        : Optional.empty();
  }

  private void recordIfSlow(long started, CancelResult result, String number) {
    Duration elapsed = Duration.ofNanos(monotonic.nanos() - started);
    if (elapsed.compareTo(SLOW) >= 0) {
      operationLog.slowForCancel(OPERATION, elapsed, result, number);
    }
  }

  /** 送られた一覧の選び方と受注番号に、答えの cancel の値を足した S2 のアドレス（BR45.5）。 */
  private static String addressAfter(
      MultiValueMap<String, String> form, String number, String value) {
    OrderChoice choice = OrderChoice.of(form);
    return OrderChoice.address(
            choice.past(),
            choice.deliveryDate(),
            choice.shippingDate(),
            choice.page(),
            Optional.of(number))
        + "&"
        + CancelNotice.CANCEL
        + "="
        + value;
  }

  /**
   * 取り消しの答えの読み分け。記録の結果と、アドレスに足す cancel の値。
   *
   * @param value done、already、tooLate、notFound のどれか
   */
  private record Answer(CancelResult result, String value) {

    private static Answer of(CancelOutcome outcome) {
      return switch (outcome) {
        case CancelOutcome.Cancelled _ -> new Answer(CancelResult.CANCELLED, "done");
        case CancelOutcome.AlreadyCancelled _ ->
            new Answer(CancelResult.ALREADY_CANCELLED, "already");
        case CancelOutcome.TooLate _ -> new Answer(CancelResult.TOO_LATE, "tooLate");
        case CancelOutcome.NotFound _ -> new Answer(CancelResult.NOT_FOUND, "notFound");
      };
    }
  }
}
