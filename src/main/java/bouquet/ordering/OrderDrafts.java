package bouquet.ordering;

import bouquet.ordering.calculation.DraftLimits;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * 入力の途中の保存と読み出し（BR32.1）。確かめに通らない値も、そのまま残す。
 *
 * <p>24 時間より前の下書きは、読むとき無いものとして消す。別の得意先の下書きは読めない（番号は呼んだ得意先のもの）。
 */
@Service
public class OrderDrafts {
  /** 1 回の一括の削除の件数。 */
  static final int PURGE_BATCH = 100;

  private final OrderDraftStore store;
  private final OrderStore orders;
  private final Clock clock;

  OrderDrafts(OrderDraftStore store, OrderStore orders, Clock clock) {
    this.store = store;
    this.orders = orders;
    this.clock = clock;
  }

  /** 得意先の下書きを保存する（全部置き換える）。 */
  public void saveDraft(String customerId, OrderDraft draft) {
    store.upsert(customerId, draft, clock.instant());
  }

  /** 得意先の下書きを読む。期限が切れていれば、消して、空を返す。 */
  public Optional<OrderDraft> loadDraft(String customerId) {
    var found = store.find(customerId);
    if (found.isPresent() && DraftLimits.isExpired(found.get().updatedAt(), clock.instant())) {
      store.delete(customerId);
      return Optional.empty();
    }
    return found;
  }

  /** 得意先の下書きを消す。 */
  public void deleteDraftOfCustomer(String customerId) {
    store.delete(customerId);
  }

  /** 期限切れの下書きを、100 件ずつ消す（U8 の入口でもある）。消した件数を返す。 */
  public int purgeExpiredDrafts() {
    return store.purge(clock.instant().minus(DraftLimits.LIFETIME), PURGE_BATCH);
  }

  /** 前回の届け先と贈り主を、下書きの形で返す。新しい受注から数え、個人情報を消した受注は使わない。 */
  public Optional<OrderDraft> previousDestination(String customerId) {
    List<Order> latest = orders.listOfCustomer(customerId, 0, 5);
    return latest.stream()
        .filter(order -> order.anonymizedAt() == null && order.recipientName() != null)
        .findFirst()
        .map(order ->
            new OrderDraft(
                null,
                null,
                order.recipientName(),
                order.recipientAddress(),
                order.recipientPhone(),
                order.senderName(),
                "",
                null));
  }
}
