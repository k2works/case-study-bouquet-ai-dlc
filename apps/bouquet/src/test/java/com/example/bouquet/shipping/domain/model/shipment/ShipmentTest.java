package com.example.bouquet.shipping.domain.model.shipment;

import com.example.bouquet.shipping.domain.model.DomainViolation;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ShipmentTest {

    private static final LocalDate SHIP_DATE = LocalDate.of(2026, 6, 9);
    private static final LocalDateTime AT = LocalDateTime.of(2026, 6, 9, 15, 30);

    @Test
    void 受注と出荷日と登録の日時を持つ出荷を登録できる() {
        Shipment shipment = Shipment.register(7L, SHIP_DATE, AT);

        assertThat(shipment.id()).isNull();
        assertThat(shipment.orderId()).isEqualTo(7L);
        assertThat(shipment.shipDate()).isEqualTo(SHIP_DATE);
        assertThat(shipment.shippedAt()).isEqualTo(AT);
    }

    @Test
    void 採番された_ID_を持つ出荷を返す() {
        Shipment saved = Shipment.register(7L, SHIP_DATE, AT).withId(new ShipmentId(3L));

        assertThat(saved.id()).isEqualTo(new ShipmentId(3L));
        assertThat(saved.orderId()).isEqualTo(7L);
    }

    @Test
    void 保存された出荷を復元できる() {
        Shipment restored = Shipment.restore(new ShipmentId(4L), 8L, SHIP_DATE, AT);

        assertThat(restored.id()).isEqualTo(new ShipmentId(4L));
        assertThat(restored.orderId()).isEqualTo(8L);
    }

    @Test
    void 出荷日と登録の日時は必須() {
        assertThatThrownBy(() -> Shipment.register(7L, null, AT)).isInstanceOf(DomainViolation.class)
                .extracting("field").isEqualTo("shipDate");
        assertThatThrownBy(() -> Shipment.register(7L, SHIP_DATE, null)).isInstanceOf(DomainViolation.class)
                .extracting("field").isEqualTo("shippedAt");
    }

    @Test
    void 受注_ID_は_1_以上() {
        assertThatThrownBy(() -> Shipment.register(0L, SHIP_DATE, AT)).isInstanceOf(DomainViolation.class)
                .extracting("field").isEqualTo("orderId");
    }
}
