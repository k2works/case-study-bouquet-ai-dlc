package bouquet.staffweb;

import bouquet.ordering.Ordering;
import bouquet.ordering.UnrecordedShipment;
import bouquet.ordering.calculation.OrderStates;
import bouquet.shared.JapaneseText;
import bouquet.staffweb.StaffWebRegistry.Link;
import bouquet.staffweb.StaffWebRegistry.MenuItem;
import bouquet.staffweb.TodayWork.NoticeBatch;
import bouquet.staffweb.TodayWork.Severity;
import bouquet.staffweb.TodayWork.TodoNotice;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Component;

/**
 * 結束と出荷が、ほかの画面に足すもの（K10、K11。BR43.1、BR43.2）。
 *
 * <p>今日の作業の「対応が必要」に、出荷日を過ぎても出荷も出荷できずも記録されていない受注（種類 shipment-unrecorded）、「今日の予定」に、出荷日が今日でまだ終わっていない件数
 * （ラベル「結束と出荷」）を足し、メニュー「結束と出荷」を足す。2 つは同じ 1 回の読み取りを共有し、どちらかが失敗しても、ほかの知らせは出る。
 */
@Component
class ShipmentNotices {
  static final String KIND = "shipment-unrecorded";
  static final String COUNT_LABEL = "結束と出荷";

  private final TodayWork work;
  private final StaffWebRegistry registry;
  private final Ordering ordering;

  ShipmentNotices(TodayWork work, StaffWebRegistry registry, Ordering ordering) {
    this.work = work;
    this.registry = registry;
    this.ordering = ordering;
  }

  @PostConstruct
  void register() {
    work.registerNoticeSource(KIND, 50, this::unrecorded);
    work.registerTodayCount(
        COUNT_LABEL,
        50,
        () -> ordering.readShipmentSummary().openToday(),
        new Link("結束と出荷へ", BundlingController.PATH));
    registry.registerMenuItem(new MenuItem("結束と出荷", BundlingController.PATH, 50, false));
  }

  private NoticeBatch unrecorded() {
    var summary = ordering.readShipmentSummary();
    var notices = summary.unrecorded().stream().map(ShipmentNotices::noticeOf).toList();
    return new NoticeBatch(summary.unrecordedTotal(), notices);
  }

  private static TodoNotice noticeOf(UnrecordedShipment shipment) {
    var state = OrderStates.labelOf(shipment.status());
    return new TodoNotice(
        KIND,
        50,
        Severity.ATTENTION,
        "受注 %s の出荷が記録されていません".formatted(shipment.orderNumber()),
        "出荷日 %s を過ぎています（今は「%s」）。".formatted(JapaneseText.date(shipment.shipDate()), state),
        new Link(
            "受注を開く", OrderNotices.ORDERS + "/" + BasicInfoPages.encode(shipment.orderNumber())),
        shipment.shipDate());
  }
}
