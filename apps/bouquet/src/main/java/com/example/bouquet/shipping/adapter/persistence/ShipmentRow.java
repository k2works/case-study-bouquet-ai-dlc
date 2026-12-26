package com.example.bouquet.shipping.adapter.persistence;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** shp_shipment の 1 行（MyBatis の入出力）。 */
public class ShipmentRow {

    private Long shipmentId;
    private long orderId;
    private LocalDate shipDate;
    private LocalDateTime shippedAt;

    public Long getShipmentId() {
        return shipmentId;
    }

    public void setShipmentId(Long shipmentId) {
        this.shipmentId = shipmentId;
    }

    public long getOrderId() {
        return orderId;
    }

    public void setOrderId(long orderId) {
        this.orderId = orderId;
    }

    public LocalDate getShipDate() {
        return shipDate;
    }

    public void setShipDate(LocalDate shipDate) {
        this.shipDate = shipDate;
    }

    public LocalDateTime getShippedAt() {
        return shippedAt;
    }

    public void setShippedAt(LocalDateTime shippedAt) {
        this.shippedAt = shippedAt;
    }
}
