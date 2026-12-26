package com.example.bouquet.order.domain.model.order;

import com.example.bouquet.order.domain.model.DomainViolation;
import org.jmolecules.ddd.annotation.ValueObject;

import java.time.LocalDate;

/**
 * 受注の絞り込みの条件（US-08）
 *
 * <p>出荷日・届け日の期間と状態。指定した条件はすべて満たす（AND）。日付は端を含む期間で、開始だけ・終了だけも
 * 指定できる（同じ日を入れれば単日）。指定しない条件（null）は、絞り込まない。
 */
@ValueObject
public record OrderSearch(LocalDate shipDateFrom, LocalDate shipDateTo, LocalDate deliveryDateFrom,
                          LocalDate deliveryDateTo, OrderStatus status) {

    public OrderSearch {
        if (shipDateFrom != null && shipDateTo != null && shipDateTo.isBefore(shipDateFrom)) {
            throw new DomainViolation("shipDateTo", "出荷日の終了は、開始と同じか後の日にしてください");
        }
        if (deliveryDateFrom != null && deliveryDateTo != null && deliveryDateTo.isBefore(deliveryDateFrom)) {
            throw new DomainViolation("deliveryDateTo", "届け日の終了は、開始と同じか後の日にしてください");
        }
    }

    public static OrderSearch of(LocalDate shipDateFrom, LocalDate shipDateTo, LocalDate deliveryDateFrom,
                                 LocalDate deliveryDateTo, OrderStatus status) {
        return new OrderSearch(shipDateFrom, shipDateTo, deliveryDateFrom, deliveryDateTo, status);
    }

    /** 条件なし（すべての受注）。 */
    public static OrderSearch none() {
        return new OrderSearch(null, null, null, null, null);
    }

    /** 条件が 1 つもないか。 */
    public boolean isEmpty() {
        return shipDateFrom == null && shipDateTo == null && deliveryDateFrom == null && deliveryDateTo == null
                && status == null;
    }

    /** 受注が、すべての条件に一致するか。 */
    public boolean matches(Order order) {
        return within(order.shipDate(), shipDateFrom, shipDateTo)
                && within(order.deliveryDate(), deliveryDateFrom, deliveryDateTo)
                && (status == null || status == order.status());
    }

    private static boolean within(LocalDate date, LocalDate from, LocalDate to) {
        return (from == null || !date.isBefore(from)) && (to == null || !date.isAfter(to));
    }
}
