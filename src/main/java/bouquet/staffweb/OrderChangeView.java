package bouquet.staffweb;

import bouquet.ordering.DeliveryChangeCheck;
import bouquet.ordering.NearDate;
import bouquet.ordering.Order;
import bouquet.ordering.OrderDeliveryChange;
import bouquet.ordering.Ordering;
import bouquet.ordering.calculation.DeliveryChangeOutcome;
import bouquet.ordering.calculation.DeliveryDates;
import bouquet.ordering.calculation.OrderStates;
import bouquet.shared.Actor;
import bouquet.shared.BusinessCalendar;
import bouquet.shared.JapaneseText;
import bouquet.shared.Refusal;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 受注の画面（S6）に足す、届け日の変更の確かめの結果と、変更の履歴の見せ方（BR36.2、BR36.3、BR37.2）。
 *
 * <p>確かめも履歴の読み込みも、読めなかったときは、受注の内容は見せて、その部分だけに案内を示す。
 */
@Component
class OrderChangeView {
  private static final Logger LOG = LoggerFactory.getLogger(OrderChangeView.class);

  static final String BUSY = "ただいま混み合っているため、確かめられませんでした。しばらくしてから、もう一度お試しください。";
  static final String HISTORY_FAILED = "履歴を読めませんでした。";
  static final String CHECK_FAILED = "届け日を確かめられませんでした。もう一度お試しください。";

  private final Ordering ordering;
  private final BusinessCalendar calendar;

  OrderChangeView(Ordering ordering, BusinessCalendar calendar) {
    this.ordering = ordering;
    this.calendar = calendar;
  }

  /** 履歴の 1 行。 */
  public record HistoryRow(
      int changeNo, String previous, String next, String staffId, String changedAt) {}

  /** 近い日の 1 つ。 */
  public record Near(String value, String label) {}

  /**
   * 受注の画面の見せるものを足し、答えの状態を返す。
   *
   * @param newDate 確かめる新しい届け日（問い合わせの文字のまま）。確かめないなら null か空
   */
  int addTo(Map<String, Object> model, Actor actor, Order order, @Nullable String newDate) {
    var accepted = order.status().equals(OrderStates.ACCEPTED);
    model.put("canChange", accepted);
    model.put("newDateValue", newDate == null ? "" : newDate);
    model.put("check", null);
    model.put("checkMessage", null);
    addHistory(model, actor, order.orderNumber());
    if (!accepted || newDate == null || newDate.isBlank()) {
      return 200;
    }
    LocalDate parsed;
    try {
      parsed = LocalDate.parse(newDate.strip());
    } catch (DateTimeException e) {
      model.put("checkMessage", "新しい届け日は、2026-04-14 の形で入れてください。");
      return 422;
    }
    return addCheck(model, actor, order, parsed);
  }

  private int addCheck(Map<String, Object> model, Actor actor, Order order, LocalDate newDate) {
    try {
      var result = ordering.checkDeliveryChange(actor, order.orderNumber(), newDate);
      if (!result.isDone()) {
        return refused(model, result.refusal());
      }
      var check = result.value();
      model.put("check", viewOf(check));
      return 200;
    } catch (RuntimeException e) {
      LOG.atError()
          .addKeyValue("event", "order.delivery-check-failed")
          .addKeyValue("orderNumber", order.orderNumber())
          .setCause(e)
          .log("届け日の確かめを読めませんでした。");
      model.put("checkMessage", CHECK_FAILED);
      return 500;
    }
  }

  private static int refused(Map<String, Object> model, Refusal refusal) {
    if (refusal.reason().equals("lock-timeout")) {
      model.put("checkMessage", BUSY);
      return 503;
    }
    model.put("checkMessage", CHECK_FAILED);
    return 500;
  }

  private void addHistory(Map<String, Object> model, Actor actor, String orderNumber) {
    model.put("history", List.<HistoryRow>of());
    model.put("historyMessage", null);
    try {
      var result = ordering.listDeliveryChanges(actor, orderNumber);
      if (!result.isDone()) {
        model.put("historyMessage", HISTORY_FAILED);
        return;
      }
      model.put("history", result.value().stream().map(OrderChangeView::rowOf).toList());
    } catch (RuntimeException e) {
      LOG.atError()
          .addKeyValue("event", "order.history-read-failed")
          .addKeyValue("orderNumber", orderNumber)
          .setCause(e)
          .log("届け日の変更の履歴を読めませんでした。");
      model.put("historyMessage", HISTORY_FAILED);
    }
  }

  private static HistoryRow rowOf(OrderDeliveryChange change) {
    return new HistoryRow(
        change.changeNo(),
        JapaneseText.date(change.previousDeliveryDate()),
        JapaneseText.date(change.newDeliveryDate()),
        change.staffId(),
        JapaneseText.dateTime(change.changedAt()));
  }

  /** 確かめの結果の見せ方。 */
  public record CheckView(
      String outcome,
      String message,
      boolean canConfirm,
      int version,
      String newDate,
      List<Near> near,
      List<String> blockers) {}

  private CheckView viewOf(DeliveryChangeCheck check) {
    var newDate = check.newDeliveryDate();
    var label = JapaneseText.date(newDate);
    var near =
        check.nearDates().stream()
            .map(NearDate::deliveryDate)
            .map(date -> new Near(date.toString(), JapaneseText.date(date)))
            .toList();
    var blockers =
        check.blockers().stream()
            .map(blocker ->
                "%s が %s に %d 本足りません（最短の入荷は %s）"
                    .formatted(
                        blocker.itemCode(),
                        JapaneseText.shortDate(blocker.date()),
                        blocker.quantity(),
                        JapaneseText.shortDate(blocker.earliestArrival())))
            .toList();
    var message =
        switch (check.outcome()) {
          case CHANGEABLE -> label + " に変更できます。";
          case NOT_CHANGEABLE ->
              near.isEmpty()
                  ? label + " には材料が間に合わず、変更できません。近い日もありません。"
                  : label + " には材料が間に合わず、変更できません。変更できる近い日を示します。";
          case OUT_OF_RANGE -> DeliveryDates.rangeMessage(calendar.today());
          case SAME_DATE -> "今の届け日と同じです。";
          case NOT_ACCEPTED ->
              "この受注は「%s」のため、届け日を変えられません。".formatted(OrderStates.labelOf(check.status()));
        };
    return new CheckView(
        check.outcome().name(),
        message,
        check.outcome() == DeliveryChangeOutcome.CHANGEABLE,
        check.orderVersion(),
        newDate.toString(),
        near,
        blockers);
  }
}
