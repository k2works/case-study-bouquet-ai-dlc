package bouquet.privacy;

import bouquet.privacy.backup.BackupCatalog;
import bouquet.shared.Result;
import java.time.LocalDate;
import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * 戻した後の確かめ (b) から (e)（BR49.4。reliability-design.md の 8.5）。どれも、失敗した手がかり（個人情報を含まない）を返し、成功なら空を返す。
 *
 * <p>試験が 1 つずつ失敗させられるように、確かめごとに分けてある。
 */
@Component
class RestoreChecks {
  static final String COUNTS = "counts";
  static final String RECONCILIATION = "reconciliation";
  static final String PERSONAL_INFO = "personal-info";
  static final String CHECKING = "checking";

  private final ErasureStore store;
  private final ErasureService erasure;
  private final Retention retention;
  private final BackupCatalog catalog;
  private final ObjectProvider<ReconciliationCheck> reconciliation;

  RestoreChecks(
      ErasureStore store,
      ErasureService erasure,
      Retention retention,
      BackupCatalog catalog,
      ObjectProvider<ReconciliationCheck> reconciliation) {
    this.store = store;
    this.erasure = erasure;
    this.retention = retention;
    this.catalog = catalog;
    this.reconciliation = reconciliation;
  }

  /** (b) 消し直しの後の件数と本数が、控えの一覧と同じ。一覧のない控えは省く。 */
  Optional<String> counts(RestoreMarker marker) {
    var entry = catalog.find(marker.backupName());
    if (entry.isEmpty() || entry.get().manifest() == null) {
      return Optional.empty();
    }
    var expected = entry.get().manifest();
    var actual = store.counts();
    var same =
        actual.orders() == expected.orderCount()
            && actual.lots() == expected.stockLotCount()
            && actual.remaining() == expected.stockRemainingTotal()
            && actual.purchases() == expected.purchaseOrderCount()
            && actual.quantity() == expected.purchaseQuantityTotal();
    return same ? Optional.empty() : Optional.of("件数と本数が控えの一覧と合いません。");
  }

  /** (c) 受注と使用予定にずれがない。 */
  Optional<String> reconciled() {
    var check = reconciliation.getIfAvailable();
    if (check == null) {
      return Optional.of("受注と使用予定の確かめを動かせません。");
    }
    var result = check.run();
    if (result.isDone()) {
      return Optional.empty();
    }
    // ずれの文は、注文番号と数だけ（個人情報を含まない）。長いときは先頭だけ。
    var details = String.valueOf(((Result.Refused<String>) result).refusal().details());
    var head = details.length() > 200 ? details.substring(0, 200) : details;
    return Optional.of("受注と使用予定にずれがあります: " + head.strip());
  }

  /** (d) 期限が過ぎた受注と、求めの得意先に、個人情報が残らない。 */
  Optional<String> personalInfoGone(LocalDate today) {
    var left = store.personalInfoRemaining(erasure.erasedCustomerIds());
    var expired = retention.run(today).orders();
    return left == 0 && expired == 0
        ? Optional.empty()
        : Optional.of("個人情報が残っています（求めの得意先 " + left + " 件、期限切れの受注 " + expired + " 件）。");
  }

  /** (e) 確かめ中（checking）のまま残った求めがない。 */
  Optional<String> noneChecking() {
    var remaining = erasure.checkingRequests();
    return remaining == 0 ? Optional.empty() : Optional.of("確かめ中の求めが " + remaining + " 件残っています。");
  }
}
