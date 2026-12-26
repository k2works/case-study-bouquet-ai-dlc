package com.example.bouquet.shipping.domain.model.shipment;

import com.example.bouquet.shipping.domain.model.DomainViolation;
import org.jmolecules.ddd.annotation.AggregateRoot;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 出荷（集約ルート）
 *
 * <p>受注に対する出荷の実績。受注 1 件につき出荷は 1 件。出荷日は受注の出荷日で、登録した日時は別に持つ
 * （出荷日が過ぎてから救済で登録した場合に、両者が異なる）。
 */
@AggregateRoot
public class Shipment {

    private final ShipmentId id;
    private final long orderId;
    private final LocalDate shipDate;
    private final LocalDateTime shippedAt;

    private Shipment(ShipmentId id, long orderId, LocalDate shipDate, LocalDateTime shippedAt) {
        this.id = id;
        this.orderId = orderId;
        this.shipDate = shipDate;
        this.shippedAt = shippedAt;
    }

    /** 出荷を登録する。 */
    public static Shipment register(long orderId, LocalDate shipDate, LocalDateTime shippedAt) {
        if (orderId < 1) {
            throw new DomainViolation("orderId", "受注を指定してください");
        }
        if (shipDate == null) {
            throw new DomainViolation("shipDate", "出荷日は必須です");
        }
        if (shippedAt == null) {
            throw new DomainViolation("shippedAt", "出荷を登録した日時は必須です");
        }
        return new Shipment(null, orderId, shipDate, shippedAt);
    }

    /** 保存された出荷を復元する。 */
    public static Shipment restore(ShipmentId id, long orderId, LocalDate shipDate, LocalDateTime shippedAt) {
        return new Shipment(id, orderId, shipDate, shippedAt);
    }

    /** 採番された ID を持つ出荷を返す。 */
    public Shipment withId(ShipmentId newId) {
        return new Shipment(newId, orderId, shipDate, shippedAt);
    }

    public ShipmentId id() {
        return id;
    }

    public long orderId() {
        return orderId;
    }

    public LocalDate shipDate() {
        return shipDate;
    }

    public LocalDateTime shippedAt() {
        return shippedAt;
    }
}
