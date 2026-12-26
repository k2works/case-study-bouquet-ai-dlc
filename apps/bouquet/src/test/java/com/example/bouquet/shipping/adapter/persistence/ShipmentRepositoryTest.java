package com.example.bouquet.shipping.adapter.persistence;

import com.example.bouquet.shipping.domain.model.shipment.Shipment;
import com.example.bouquet.shipping.domain.model.shipment.ShipmentRepository;
import com.example.bouquet.shipping.domain.model.shipment.ShipmentRepository.DuplicateShipment;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.boot.test.autoconfigure.MybatisTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 結合テスト（H2。PostgreSQL 互換モード）。V1〜V5 のマイグレーションが適用された DB に対して実行する。 */
@MybatisTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(MyBatisShipmentRepository.class)
class ShipmentRepositoryTest {

    private static final LocalDate SHIP_DATE = LocalDate.of(2026, 6, 9);
    private static final LocalDateTime AT = LocalDateTime.of(2026, 6, 9, 15, 30);

    @Autowired
    ShipmentRepository repository;

    @Test
    void 保存すると採番され_受注で読み出せる() {
        Shipment saved = repository.save(Shipment.register(9_001L, SHIP_DATE, AT));

        assertThat(saved.id()).isNotNull();
        Shipment found = repository.findByOrderId(9_001L).orElseThrow();
        assertThat(found.id()).isEqualTo(saved.id());
        assertThat(found.shipDate()).isEqualTo(SHIP_DATE);
        assertThat(found.shippedAt()).isEqualTo(AT);
    }

    @Test
    void 出荷のない受注は空を返す() {
        assertThat(repository.findByOrderId(9_999L)).isEmpty();
    }

    @Test
    void 同じ受注の出荷は二重に保存できない() {
        repository.save(Shipment.register(9_002L, SHIP_DATE, AT));

        assertThatThrownBy(() -> repository.save(Shipment.register(9_002L, SHIP_DATE, AT)))
                .isInstanceOf(DuplicateShipment.class);
    }
}
