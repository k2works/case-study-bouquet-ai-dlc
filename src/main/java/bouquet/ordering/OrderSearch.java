package bouquet.ordering;

import bouquet.accounts.CustomerAccounts;
import bouquet.ordering.calculation.SearchWords;
import bouquet.shared.Page;
import bouquet.shared.database.Transactions;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * 受注の検索（S6 の裏、BR34.1）。絞り込みの組み立てと、読み取りの打ち切り（1.5 秒）を持つ。
 *
 * <p>検索の語は、文の値としてだけ渡す。記録にも、失敗の原因の文にも出さない。
 */
@Component
class OrderSearch {
  /** 検索の打ち切り。 */
  static final Duration LIMIT = Duration.ofMillis(1500);

  private final OrderStore store;
  private final CustomerAccounts customers;
  private final Transactions transactions;

  OrderSearch(OrderStore store, CustomerAccounts customers, Transactions transactions) {
    this.store = store;
    this.customers = customers;
    this.transactions = transactions;
  }

  Page<Order> search(OrderCriteria criteria, int pageNumber) {
    var params = new HashMap<String, Object>();
    var conditions = new ArrayList<String>();
    var word = criteria.keyword() == null ? "" : SearchWords.clean(criteria.keyword());
    if (!word.isEmpty()) {
      var asNumber = SearchWords.asOrderNumber(word);
      if (asNumber.isPresent()) {
        conditions.add("order_number = :orderNumber");
        params.put("orderNumber", asNumber.get());
      } else {
        // 得意先の氏名は、accounts に探してもらい、番号で絞る。届け先の氏名は、受注の表で探す。
        var ids = customers.findCustomersByName(word);
        params.put("pattern", "%" + SearchWords.escapeLike(word) + "%");
        if (ids.isEmpty()) {
          conditions.add("recipient_name LIKE :pattern ESCAPE '\\'");
        } else {
          conditions.add(
              "(customer_id IN (:customerIds) OR recipient_name LIKE :pattern ESCAPE '\\')");
          params.put("customerIds", ids);
        }
      }
    }
    range(
        conditions,
        params,
        "delivery_date",
        criteria.deliveryDateFrom(),
        criteria.deliveryDateTo(),
        "delivery");
    range(conditions, params, "ship_date", criteria.shipDateFrom(), criteria.shipDateTo(), "ship");
    range(
        conditions,
        params,
        "could_not_ship_on",
        criteria.couldNotShipOnFrom(),
        criteria.couldNotShipOnTo(),
        "couldNotShip");
    if (criteria.statuses() != null && !criteria.statuses().isEmpty()) {
      conditions.add("status IN (:statuses)");
      params.put("statuses", criteria.statuses());
    }
    if (criteria.customerId() != null) {
      conditions.add("customer_id = :customerId");
      params.put("customerId", criteria.customerId());
    }
    var where = conditions.isEmpty() ? "" : "WHERE " + String.join(" AND ", conditions);
    return transactions.readWithin(
        LIMIT,
        () -> {
          var total = store.count(where, params);
          return Page.load(
              pageNumber, total, offset -> store.search(where, params, offset, Page.SIZE));
        });
  }

  /** 得意先 1 人の履歴。新しい注文を先に、20 件ずつ。 */
  Page<Order> history(String customerId, int pageNumber, int size) {
    return transactions.readWithin(
        LIMIT,
        () -> {
          var total = store.countOfCustomer(customerId);
          var last = Math.max(1, (total + size - 1) / size);
          var offset = (Math.clamp(pageNumber, 1, last) - 1) * size;
          List<Order> items = store.listOfCustomer(customerId, offset, size);
          return new Page<>(items, total, offset, size);
        });
  }

  private static void range(
      List<String> conditions,
      Map<String, Object> params,
      String column,
      java.time.LocalDate from,
      java.time.LocalDate to,
      String name) {
    if (from != null) {
      conditions.add(column + " >= :" + name + "From");
      params.put(name + "From", from);
    }
    if (to != null) {
      conditions.add(column + " <= :" + name + "To");
      params.put(name + "To", to);
    }
  }
}
