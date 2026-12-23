package bouquet.staffweb;

import bouquet.catalog.Catalog;
import bouquet.catalog.Item;
import bouquet.shared.BusinessCalendar;
import bouquet.shared.JapaneseText;
import bouquet.shared.database.Transactions;
import bouquet.staffweb.StaffWebRegistry.Link;
import bouquet.staffweb.TodayWork.NoticeBatch;
import bouquet.staffweb.TodayWork.Severity;
import bouquet.staffweb.TodayWork.TodoNotice;
import bouquet.stockplanning.StockPlanning;
import bouquet.stockplanning.calculation.Shortage;
import jakarta.annotation.PostConstruct;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * 在庫予定が今日の作業に足す、知らせの種類（K10、BR18）。
 *
 * <p>間に合わない不足と間に合う不足は、それぞれが自分で不足を決める。1 つが遅れても、もう 1 つは出る。
 */
@Component
class StockNotices {
  static final String LATE = "間に合わない不足";
  static final String IN_TIME = "間に合う不足";
  static final String EXPIRED = "期限";

  /** 不足を探す日数。発注のリードタイムを見通せる長さにする。 */
  private static final int DAYS = 30;

  private final TodayWork work;
  private final StockPlanning planning;
  private final Catalog catalog;
  private final Transactions transactions;
  private final BusinessCalendar calendar;

  StockNotices(
      TodayWork work,
      StockPlanning planning,
      Catalog catalog,
      Transactions transactions,
      BusinessCalendar calendar) {
    this.work = work;
    this.planning = planning;
    this.catalog = catalog;
    this.transactions = transactions;
    this.calendar = calendar;
  }

  @PostConstruct
  void register() {
    work.registerNoticeSource(LATE, 10, () -> shortages(false));
    work.registerNoticeSource(IN_TIME, 20, () -> shortages(true));
    work.registerNoticeSource(EXPIRED, 40, this::expired);
    work.registerTodayCount(
        "期限が来た入荷分",
        40,
        () -> transactions.readWithin(TodayWork.LIMIT, planning::countExpiredLots),
        new Link("廃棄の記録へ", "/disposals"));
  }

  private NoticeBatch shortages(boolean isInTime) {
    return transactions.readWithin(
        TodayWork.LIMIT,
        () -> {
          var found =
              planning.listShortages(null, calendar.today(), DAYS).value().stream()
                  .filter(isInTime ? Shortage::inTime : Predicate.not(Shortage::inTime))
                  .toList();
          var names = namesOf(found.stream().map(Shortage::itemCode).distinct().toList());
          var notices =
              found.stream()
                  .limit(TodayWork.NOTICES_PER_KIND)
                  .map(shortage -> noticeOf(shortage, names))
                  .toList();
          return new NoticeBatch(found.size(), notices);
        });
  }

  private TodoNotice noticeOf(Shortage shortage, Map<String, String> names) {
    var name = names.getOrDefault(shortage.itemCode(), "");
    var title =
        "%s %s の %s に %d本が足りません"
            .formatted(
                shortage.itemCode(),
                name,
                JapaneseText.shortDate(shortage.date()),
                shortage.quantity());
    var deadline = JapaneseText.shortDate(shortage.orderDeadline());
    var detail =
        shortage.inTime()
            ? "%s までに発注すると間に合います。".formatted(deadline)
            : "発注の最終日 %s を過ぎています。%s"
                .formatted(
                    deadline,
                    shortage.affectedOrders().isEmpty()
                        ? ""
                        : "影響を受ける受注: " + String.join("、", shortage.affectedOrders()));
    return new TodoNotice(
        shortage.inTime() ? IN_TIME : LATE,
        shortage.inTime() ? 20 : 10,
        shortage.inTime() ? Severity.ATTENTION : Severity.CRITICAL,
        title,
        detail.strip(),
        new Link("在庫予定を見る", "/items/" + shortage.itemCode() + "/forecast"),
        shortage.orderDeadline(),
        Map.of(
            "itemCode", shortage.itemCode(),
            "date", shortage.date().toString(),
            "quantity", String.valueOf(shortage.quantity())));
  }

  private NoticeBatch expired() {
    return transactions.readWithin(
        TodayWork.LIMIT,
        () -> {
          var page = planning.listExpiredLots(1);
          var notices =
              page.items().stream()
                  .limit(TodayWork.NOTICES_PER_KIND)
                  .map(expired -> {
                    var lot = expired.lot();
                    var title =
                        "%s %s の %d本（%s 入荷）が%s"
                            .formatted(
                                lot.itemCode(),
                                expired.itemName(),
                                lot.remainingQuantity(),
                                JapaneseText.shortDate(lot.arrivalDate()),
                                expired.isOverdue() ? "期限を過ぎています" : "今日が期限です");
                    return new TodoNotice(
                        EXPIRED,
                        40,
                        expired.isOverdue() ? Severity.CRITICAL : Severity.ATTENTION,
                        title,
                        "期限は " + JapaneseText.shortDate(lot.expiryDate()) + " です。",
                        new Link("廃棄を記録する", "/disposals"),
                        lot.expiryDate());
                  })
                  .toList();
          return new NoticeBatch(page.total(), notices);
        });
  }

  private Map<String, String> namesOf(List<String> codes) {
    if (codes.isEmpty()) {
      return Map.of();
    }
    return catalog.getItems(codes).stream().collect(Collectors.toMap(Item::itemCode, Item::name));
  }
}
