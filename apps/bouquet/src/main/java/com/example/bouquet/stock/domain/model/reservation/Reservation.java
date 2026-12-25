package com.example.bouquet.stock.domain.model.reservation;

import com.example.bouquet.stock.domain.model.DomainViolation;
import org.jmolecules.ddd.annotation.Entity;

import java.time.LocalDate;

/**
 * 確保
 *
 * <p>受注の出荷日に、単品の数量を引き当てた出庫予定。受注ごとに 1 件。
 */
@Entity
public record Reservation(long orderId, LocalDate shipDate, int quantity) {

    public Reservation {
        if (shipDate == null) {
            throw new DomainViolation("shipDate", "出荷日は必須です");
        }
        if (quantity < 1) {
            throw new DomainViolation("quantity", "確保の数量は 1 以上にしてください");
        }
    }

    public Reservation movedTo(LocalDate newShipDate) {
        return new Reservation(orderId, newShipDate, quantity);
    }
}
