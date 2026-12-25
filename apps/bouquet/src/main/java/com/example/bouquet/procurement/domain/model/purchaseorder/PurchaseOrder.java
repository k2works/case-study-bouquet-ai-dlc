package com.example.bouquet.procurement.domain.model.purchaseorder;

import com.example.bouquet.procurement.domain.model.DomainViolation;
import org.jmolecules.ddd.annotation.AggregateRoot;

import java.time.LocalDate;
import java.util.Optional;

/**
 * 発注
 *
 * <p>仕入先への単品の発注。数量は購入単位の倍数、入荷予定日は発注日 + リードタイム以降、仕入先は単品の仕入先に限る（BR-07）。
 * 状態は発注済 → 入荷済のみで、入荷は 1 回（分納なし）。受取数量は発注と違ってもよく、差異を記録する。
 * 発注は人の操作でのみ作る（BR-08）。
 */
@AggregateRoot
public class PurchaseOrder {

    private final PurchaseOrderId id;
    private final long itemId;
    private final long supplierId;
    private final int quantity;
    private final LocalDate orderedDate;
    private final LocalDate expectedDate;
    private final long version;
    private OrderStatus status;
    private Arrival arrival;

    private PurchaseOrder(PurchaseOrderId id, long itemId, long supplierId, int quantity, LocalDate orderedDate,
                          LocalDate expectedDate, OrderStatus status, long version, Arrival arrival) {
        this.id = id;
        this.itemId = itemId;
        this.supplierId = supplierId;
        this.quantity = quantity;
        this.orderedDate = orderedDate;
        this.expectedDate = expectedDate;
        this.status = status;
        this.version = version;
        this.arrival = arrival;
    }

    /** 発注を登録する。条件を満たさなければ {@link DomainViolation}。 */
    public static PurchaseOrder place(long itemId, long supplierId, int quantity, LocalDate orderedDate,
                                      LocalDate expectedDate, OrderTerms terms) {
        if (orderedDate == null) {
            throw new DomainViolation("orderedDate", "発注日を入力してください");
        }
        if (supplierId != terms.supplierId()) {
            throw new DomainViolation("supplierId", "発注先は、単品の仕入先に限られます");
        }
        if (quantity < 1 || quantity % terms.purchaseUnit() != 0) {
            throw new DomainViolation("quantity", "購入単位（" + terms.purchaseUnit() + "）の倍数で入力してください");
        }
        if (expectedDate == null) {
            throw new DomainViolation("expectedDate", "入荷予定日を入力してください");
        }
        LocalDate earliest = orderedDate.plusDays(terms.leadTimeDays());
        if (expectedDate.isBefore(earliest)) {
            throw new DomainViolation("expectedDate", "入荷予定日は " + earliest + " 以降にしてください");
        }
        return new PurchaseOrder(null, itemId, supplierId, quantity, orderedDate, expectedDate,
                OrderStatus.ORDERED, 0, null);
    }

    /** 保存された発注を復元する。 */
    public static PurchaseOrder restore(PurchaseOrderId id, long itemId, long supplierId, int quantity,
                                        LocalDate orderedDate, LocalDate expectedDate, OrderStatus status,
                                        long version, Arrival arrival) {
        return new PurchaseOrder(id, itemId, supplierId, quantity, orderedDate, expectedDate, status, version,
                arrival);
    }

    /** 採番された ID を持つ発注を返す。 */
    public PurchaseOrder withId(PurchaseOrderId newId) {
        return new PurchaseOrder(newId, itemId, supplierId, quantity, orderedDate, expectedDate, status, version,
                arrival);
    }

    /**
     * 入荷を登録する。受取数量は 1 以上で、発注の数量と違ってもよい。差異（受取 − 発注）を記録する。
     * 入荷済の発注には登録できない。入荷日は発注日以降、今日以前。
     */
    public Arrival receive(LocalDate arrivalDate, int receivedQuantity, String note, LocalDate today) {
        if (status != OrderStatus.ORDERED) {
            throw new DomainViolation("status", "すでに入荷済の発注です");
        }
        if (arrivalDate == null) {
            throw new DomainViolation("arrivalDate", "入荷日を入力してください");
        }
        if (arrivalDate.isAfter(today)) {
            throw new DomainViolation("arrivalDate", "入荷日は今日以前にしてください");
        }
        if (arrivalDate.isBefore(orderedDate)) {
            throw new DomainViolation("arrivalDate", "入荷日は発注日（" + orderedDate + "）以降にしてください");
        }
        if (receivedQuantity < 1) {
            throw new DomainViolation("quantity", "受取数量は 1 以上で入力してください");
        }
        String trimmed = note == null || note.isBlank() ? null : note.strip();
        Arrival received = new Arrival(arrivalDate, receivedQuantity, receivedQuantity - quantity, trimmed);
        this.arrival = received;
        this.status = OrderStatus.RECEIVED;
        return received;
    }

    public PurchaseOrderId id() {
        return id;
    }

    public long itemId() {
        return itemId;
    }

    public long supplierId() {
        return supplierId;
    }

    public int quantity() {
        return quantity;
    }

    public LocalDate orderedDate() {
        return orderedDate;
    }

    public LocalDate expectedDate() {
        return expectedDate;
    }

    public OrderStatus status() {
        return status;
    }

    public long version() {
        return version;
    }

    public Optional<Arrival> arrival() {
        return Optional.ofNullable(arrival);
    }
}
