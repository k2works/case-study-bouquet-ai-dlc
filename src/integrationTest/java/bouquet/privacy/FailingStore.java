package bouquet.privacy;

import bouquet.accounts.CustomerAccounts;
import bouquet.accounts.CustomerRecord;
import bouquet.operationlog.NewEntry;
import bouquet.operationlog.OperationLog;
import bouquet.ordering.OrderDrafts;
import bouquet.ordering.Ordering;
import bouquet.shared.Actor;
import bouquet.shared.Result;
import bouquet.shared.database.Transactions;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 消す取引の中の、決めた点で失敗させる保存の部品（テストの側だけ）。
 *
 * <p>失敗の起こし方は、例外（THROW）と、取引の接続を切る（TERMINATE。pg_terminate_backend）の 2 通り。
 */
final class FailingStore extends ErasureStore {
  /** どの働きの直後に失敗させるか。 */
  enum After {
    NEVER,
    /** 得意先の更新の後。 */
    CUSTOMER,
    /** 受注の押さえと更新の後。 */
    ORDERS,
    /** 操作の記録の更新の後。 */
    ENTRIES,
    /** 下書きの削除の後。 */
    DRAFT,
    /** 「消した」の記録を足した後（確定の前）。 */
    APPEND
  }

  /** 失敗の起こし方。 */
  enum How {
    THROW,
    TERMINATE
  }

  private final JdbcClient jdbc;
  private volatile After after = After.NEVER;
  private volatile How how = How.THROW;

  FailingStore(PrivacyCase privacy) {
    super(
        privacy.app.get(CustomerAccounts.class),
        privacy.app.get(Ordering.class),
        privacy.app.get(OrderDrafts.class),
        privacy.app.get(OperationLog.class),
        privacy.app.get(Transactions.class),
        privacy.app.get(JdbcClient.class));
    this.jdbc = privacy.app.get(JdbcClient.class);
  }

  void failAfter(After point, How method) {
    this.after = point;
    this.how = method;
  }

  void stopFailing() {
    this.after = After.NEVER;
  }

  private void maybeFail(After point) {
    if (after != point) {
      return;
    }
    if (how == How.TERMINATE) {
      jdbc.sql("SELECT pg_terminate_backend(pg_backend_pid())").query().listOfRows();
    }
    throw new IllegalStateException("差し込んだ失敗: " + point);
  }

  @Override
  Result<CustomerRecord> anonymizeCustomer(String customerId) {
    var result = super.anonymizeCustomer(customerId);
    maybeFail(After.CUSTOMER);
    return result;
  }

  @Override
  List<String> anonymizeOrders(String customerId) {
    var result = super.anonymizeOrders(customerId);
    maybeFail(After.ORDERS);
    return result;
  }

  @Override
  int anonymizeEntries(List<String> orderNumbers, String customerId) {
    var result = super.anonymizeEntries(orderNumbers, customerId);
    maybeFail(After.ENTRIES);
    return result;
  }

  @Override
  void deleteDraft(String customerId) {
    super.deleteDraft(customerId);
    maybeFail(After.DRAFT);
  }

  @Override
  void appendEntry(Actor actor, NewEntry entry) {
    super.appendEntry(actor, entry);
    maybeFail(After.APPEND);
  }
}
