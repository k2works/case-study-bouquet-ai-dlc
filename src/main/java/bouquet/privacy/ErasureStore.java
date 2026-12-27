package bouquet.privacy;

import bouquet.accounts.CustomerAccounts;
import bouquet.accounts.CustomerRecord;
import bouquet.operationlog.NewEntry;
import bouquet.operationlog.OperationLog;
import bouquet.ordering.OrderDrafts;
import bouquet.ordering.Ordering;
import bouquet.ordering.UnshippedOrder;
import bouquet.shared.Actor;
import bouquet.shared.Result;
import bouquet.shared.database.Transactions;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * 消す手順が保存場所へ行う働きを集める 1 か所。手順は、これだけを通して得意先、受注、操作の記録、下書きに触れる。
 *
 * <p>テストの側が、この部品を包み、取引の中の 6 つの点へ失敗を差し込む。
 */
@Component
class ErasureStore {
  /** 消す取引の中で、行の押さえを待つ時間と、1 つの文の時間。 */
  static final Duration LOCK_TIMEOUT = Duration.ofSeconds(3);

  static final Duration STATEMENT_TIMEOUT = Duration.ofSeconds(4);

  private final CustomerAccounts customers;
  private final Ordering ordering;
  private final OrderDrafts drafts;
  private final OperationLog operationLog;
  private final Transactions transactions;
  private final JdbcClient jdbc;

  ErasureStore(
      CustomerAccounts customers,
      Ordering ordering,
      OrderDrafts drafts,
      OperationLog operationLog,
      Transactions transactions,
      JdbcClient jdbc) {
    this.customers = customers;
    this.ordering = ordering;
    this.drafts = drafts;
    this.operationLog = operationLog;
    this.transactions = transactions;
    this.jdbc = jdbc;
  }

  Optional<CustomerRecord> findCustomer(String customerId) {
    return customers.findCustomer(customerId);
  }

  int countOrders(String customerId) {
    return ordering.listOrderNumbersOfCustomer(customerId).size();
  }

  List<UnshippedOrder> unshipped(String customerId) {
    return ordering.listUnshippedOfCustomer(customerId);
  }

  Result<Integer> suspendCustomer(String customerId) {
    return customers.suspendCustomer(customerId);
  }

  /** 1 つの取引で行う。失敗すれば全部を元に戻す。 */
  <T> Result<T> transact(Actor actor, Supplier<Result<T>> work) {
    return transactions.runInOneTransaction(actor, work);
  }

  /** 取引の中で、行の押さえと文の時間を短く切る。 */
  void limitWaits() {
    jdbc.sql("SET LOCAL lock_timeout = '" + LOCK_TIMEOUT.toMillis() + "ms'").update();
    jdbc.sql("SET LOCAL statement_timeout = '" + STATEMENT_TIMEOUT.toMillis() + "ms'").update();
  }

  /** 取引の中。得意先の行を先に押さえる。 */
  Result<CustomerRecord> anonymizeCustomer(String customerId) {
    return customers.anonymizeCustomer(customerId);
  }

  /** 取引の中。その得意先の全受注の個人情報を消し、全受注の番号を返す。 */
  List<String> anonymizeOrders(String customerId) {
    return ordering.anonymizeOrdersOfCustomer(customerId);
  }

  /** 取引の中。操作の記録の個人情報を消す。 */
  int anonymizeEntries(List<String> orderNumbers, String customerId) {
    return operationLog.anonymizeEntries(orderNumbers, customerId);
  }

  /** 取引の中。下書きを消す（なくてもよい）。 */
  void deleteDraft(String customerId) {
    drafts.deleteDraftOfCustomer(customerId);
  }

  /** 取引の中。操作の記録を足す。 */
  void appendEntry(Actor actor, NewEntry entry) {
    operationLog.appendEntry(actor, entry);
  }

  /** 件数と本数（戻した後の確かめ。控えの一覧と同じ数え方）。 */
  Counts counts() {
    return jdbc.sql(
            """
            SELECT (SELECT count(*) FROM shop_order) AS orders,
                   (SELECT count(*) FROM stock_lot) AS lots,
                   (SELECT COALESCE(sum(remaining_quantity), 0) FROM stock_lot) AS remaining,
                   (SELECT count(*) FROM purchase_order) AS purchases,
                   (SELECT COALESCE(sum(ordered_quantity), 0) FROM purchase_order) AS quantity
            """)
        .query((row, number) ->
            new Counts(
                row.getLong("orders"),
                row.getLong("lots"),
                row.getLong("remaining"),
                row.getLong("purchases"),
                row.getLong("quantity")))
        .single();
  }

  /** 件数と本数。 */
  record Counts(long orders, long lots, long remaining, long purchases, long quantity) {}

  /** 消したはずの得意先のうち、個人情報が残っているものの数（得意先の行、受注の行）。 */
  int personalInfoRemaining(java.util.Collection<String> customerIds) {
    if (customerIds.isEmpty()) {
      return 0;
    }
    return jdbc.sql(
            """
            SELECT (SELECT count(*) FROM customer
                     WHERE customer_id IN (:ids) AND anonymized_at IS NULL)
                 + (SELECT count(*) FROM shop_order
                     WHERE customer_id IN (:ids) AND anonymized_at IS NULL)
            """)
        .param("ids", customerIds)
        .query(Integer.class)
        .single();
  }

  /** 期限切れの下書き、ログインの状態、ログインの失敗の記録を、区切って消す（BR50.2）。消した件数。 */
  int purgeExpired() {
    var total = 0;
    int removed;
    do {
      removed = drafts.purgeExpiredDrafts();
      total += removed;
    } while (removed >= 100);
    total += customers.purgeExpiredSessions(100);
    total += customers.purgeExpiredAttempts(100);
    return total;
  }

  /** 1 日 1 回の処理の結果を残す。 */
  void recordDailyRun(Actor actor, String content) {
    transact(
        actor,
        () -> {
          appendEntry(actor, NewEntry.of("system.daily-run", "system", "daily", content));
          return Result.done(0);
        });
  }

  /** 戻した記録を残す。 */
  void recordRestored(Actor actor, String content) {
    transact(
        actor,
        () -> {
          appendEntry(actor, NewEntry.of("system.restored", "system", "restore", content));
          return Result.done(0);
        });
  }

  /** 取引の中。得意先を使える状態に戻す。 */
  Result<CustomerRecord> resumeCustomer(String customerId) {
    return customers.resumeCustomer(customerId);
  }
}
