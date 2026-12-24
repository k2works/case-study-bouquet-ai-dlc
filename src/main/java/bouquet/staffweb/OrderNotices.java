package bouquet.staffweb;

import bouquet.catalog.ShopContacts;
import bouquet.shared.database.Transactions;
import bouquet.staffweb.StaffWebRegistry.Link;
import bouquet.staffweb.StaffWebRegistry.MenuItem;
import bouquet.staffweb.TodayWork.NoticeBatch;
import bouquet.staffweb.TodayWork.Severity;
import bouquet.staffweb.TodayWork.TodoNotice;
import jakarta.annotation.PostConstruct;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * 受注が、ほかの画面に足すもの（K10、K11、BR34.3）。
 *
 * <p>今日の作業の「店の連絡先が未登録」の知らせと、メニュー「受注」「得意先」。連絡先が未登録だと、受けられなかった注文の案内に電話番号を添えられない。 読み込みに失敗したら、今日の作業が
 * {@code todo.source-failed}（種類 shop-contact）を残し、ほかの知らせは出る。
 */
@Component
class OrderNotices {
  static final String KIND = "shop-contact";
  static final String ORDERS = "/orders";
  static final String CUSTOMERS = "/customers";

  private final TodayWork work;
  private final StaffWebRegistry registry;
  private final ShopContacts contacts;
  private final Transactions transactions;

  OrderNotices(
      TodayWork work, StaffWebRegistry registry, ShopContacts contacts, Transactions transactions) {
    this.work = work;
    this.registry = registry;
    this.contacts = contacts;
    this.transactions = transactions;
  }

  @PostConstruct
  void register() {
    work.registerNoticeSource(KIND, 50, this::unregistered);
    registry.registerMenuItem(new MenuItem("受注", ORDERS, 40, false));
    registry.registerMenuItem(new MenuItem("得意先", CUSTOMERS, 45, false));
  }

  private NoticeBatch unregistered() {
    var found = transactions.readWithin(TodayWork.LIMIT, contacts::getShopContact);
    if (found.isPresent()) {
      return new NoticeBatch(0, List.of());
    }
    var notice =
        new TodoNotice(
            KIND,
            50,
            Severity.ATTENTION,
            "店の連絡先が登録されていません",
            "受けられなかった注文の案内に、店の電話番号を添えられません。基本情報で登録してください。",
            new Link("店の連絡先を登録する", "/basic-info/shop-contact"),
            null);
    return new NoticeBatch(1, List.of(notice));
  }
}
