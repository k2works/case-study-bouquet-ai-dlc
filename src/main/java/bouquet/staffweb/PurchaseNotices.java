package bouquet.staffweb;

import bouquet.catalog.Catalog;
import bouquet.catalog.Item;
import bouquet.purchasing.PurchaseOrder;
import bouquet.purchasing.Purchasing;
import bouquet.shared.JapaneseText;
import bouquet.shared.database.Transactions;
import bouquet.staffweb.StaffWebRegistry.Link;
import bouquet.staffweb.StaffWebRegistry.MenuItem;
import bouquet.staffweb.StaffWebRegistry.ScreenAction;
import bouquet.staffweb.TodayWork.NoticeBatch;
import bouquet.staffweb.TodayWork.Severity;
import bouquet.staffweb.TodayWork.TodoNotice;
import jakarta.annotation.PostConstruct;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * 発注が、ほかの画面に足すもの（K10、K11、BR26）。
 *
 * <p>今日の作業の「未入荷」の知らせと「今日の入荷予定」の数、メニュー、在庫予定と今日の作業の「この不足から発注する」。 「未入荷」は自分で 1 回だけ読み、在庫予定は呼ばない。
 */
@Component
class PurchaseNotices {
  static final String OVERDUE = "未入荷";

  private final TodayWork work;
  private final StaffWebRegistry registry;
  private final Purchasing purchasing;
  private final Catalog catalog;
  private final Transactions transactions;

  PurchaseNotices(
      TodayWork work,
      StaffWebRegistry registry,
      Purchasing purchasing,
      Catalog catalog,
      Transactions transactions) {
    this.work = work;
    this.registry = registry;
    this.purchasing = purchasing;
    this.catalog = catalog;
    this.transactions = transactions;
  }

  @PostConstruct
  void register() {
    work.registerNoticeSource(OVERDUE, 30, this::overdue);
    work.registerTodayCount(
        "今日の入荷予定",
        30,
        () -> transactions.readWithin(TodayWork.LIMIT, purchasing::countArrivingToday),
        new Link("入荷の記録へ", ReceiptController.PATH));
    registry.registerMenuItem(new MenuItem("発注", PurchaseController.PATH, 30, false));
    registry.registerMenuItem(new MenuItem("入荷", ReceiptController.PATH, 35, false));
    registry.registerScreenAction(
        new ScreenAction("S2", "不足の行", "この不足から発注する", PurchaseNotices::draftLink));
    registry.registerScreenAction(
        new ScreenAction("S3-1", "不足の行", "この不足から発注する", PurchaseNotices::draftLink));
    registry.registerScreenAction(
        new ScreenAction(
            "S3-1",
            "見出しの下",
            "発注する",
            context ->
                PurchaseController.PATH
                    + "?item="
                    + BasicInfoPages.encode(context.getOrDefault("itemCode", ""))));
  }

  /** 不足の単品、日、本数を、発注の入力に引き継ぐ（BR22.1）。 */
  static String draftLink(Map<String, String> context) {
    return "%s?item=%s&date=%s&quantity=%s"
        .formatted(
            PurchaseController.PATH,
            BasicInfoPages.encode(context.getOrDefault("itemCode", "")),
            BasicInfoPages.encode(context.getOrDefault("date", "")),
            BasicInfoPages.encode(context.getOrDefault("quantity", "")));
  }

  private NoticeBatch overdue() {
    return transactions.readWithin(
        TodayWork.LIMIT,
        () -> {
          var found = purchasing.readOverdue(TodayWork.NOTICES_PER_KIND);
          var names =
              found.isEmpty()
                  ? Map.<String, String>of()
                  : catalog
                      .getItems(found.stream().map(PurchaseOrder::itemCode).distinct().toList())
                      .stream()
                      .collect(Collectors.toMap(Item::itemCode, Item::name));
          List<TodoNotice> notices =
              found.stream()
                  .map(order ->
                      new TodoNotice(
                          OVERDUE,
                          30,
                          Severity.ATTENTION,
                          "%s %s の %d本（%s）が、入荷予定日 %s を過ぎても入荷していません"
                              .formatted(
                                  order.itemCode(),
                                  names.getOrDefault(order.itemCode(), ""),
                                  order.orderedQuantity(),
                                  order.purchaseNumber(),
                                  JapaneseText.shortDate(order.expectedArrivalDate())),
                          "仕入先: " + order.supplierName() + "。人が確かめてください。",
                          new Link("入荷を記録する", "/purchases/" + order.purchaseNumber() + "/receive"),
                          order.expectedArrivalDate()))
                  .toList();
          return new NoticeBatch(purchasing.countOverdue(), notices);
        });
  }
}
