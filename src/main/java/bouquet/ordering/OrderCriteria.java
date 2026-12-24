package bouquet.ordering;

import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 受注の検索の条件（K8 の searchOrders）。すべて任意で、指定した条件をすべて満たすものを探す。
 *
 * <p>keyword は、検索の語。注文番号、得意先の氏名、届け先の氏名のどれかに、一部でも当てはまるものを探す。語は記録のどこにも出さない。
 */
public record OrderCriteria(
    @Nullable String keyword,
    @Nullable LocalDate deliveryDateFrom,
    @Nullable LocalDate deliveryDateTo,
    @Nullable LocalDate shipDateFrom,
    @Nullable LocalDate shipDateTo,
    @Nullable LocalDate couldNotShipOnFrom,
    @Nullable LocalDate couldNotShipOnTo,
    @Nullable List<String> statuses,
    @Nullable String customerId) {

  /** 何も絞らない条件。 */
  public static OrderCriteria all() {
    return new OrderCriteria(null, null, null, null, null, null, null, null, null);
  }
}
