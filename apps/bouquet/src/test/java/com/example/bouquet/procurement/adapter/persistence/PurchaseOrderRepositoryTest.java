package com.example.bouquet.procurement.adapter.persistence;

import com.example.bouquet.procurement.domain.model.purchaseorder.OrderStatus;
import com.example.bouquet.procurement.domain.model.purchaseorder.OrderTerms;
import com.example.bouquet.procurement.domain.model.purchaseorder.PurchaseOrder;
import com.example.bouquet.procurement.domain.model.purchaseorder.PurchaseOrderId;
import com.example.bouquet.procurement.domain.model.purchaseorder.PurchaseOrderRepository;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.boot.test.autoconfigure.MybatisTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/** 結合テスト（H2。PostgreSQL 互換モード）。V1・V2 のマイグレーションが適用された DB に対して実行する。 */
@MybatisTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(MyBatisPurchaseOrderRepository.class)
class PurchaseOrderRepositoryTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 6, 1);
    private static final OrderTerms TERMS = new OrderTerms(10, 3, 7L);

    @Autowired
    PurchaseOrderRepository repository;

    private PurchaseOrder newOrder(long itemId) {
        return repository.save(PurchaseOrder.place(itemId, 7L, 20, TODAY, TODAY.plusDays(4), TERMS));
    }

    @Test
    void 発注を保存するとIDが採番され検索できる() {
        PurchaseOrder saved = newOrder(1L);

        assertThat(saved.id()).isNotNull();
        PurchaseOrder found = repository.findById(saved.id()).orElseThrow();
        assertThat(found.itemId()).isEqualTo(1L);
        assertThat(found.supplierId()).isEqualTo(7L);
        assertThat(found.quantity()).isEqualTo(20);
        assertThat(found.orderedDate()).isEqualTo(TODAY);
        assertThat(found.expectedDate()).isEqualTo(TODAY.plusDays(4));
        assertThat(found.status()).isEqualTo(OrderStatus.ORDERED);
        assertThat(found.arrival()).isEmpty();
    }

    @Test
    void 存在しない発注は空() {
        assertThat(repository.findById(new PurchaseOrderId(987654L))).isEmpty();
        assertThat(repository.findByIdForUpdate(new PurchaseOrderId(987654L))).isEmpty();
    }

    @Test
    void 入荷を保存すると状態と入荷が復元される() {
        PurchaseOrder saved = newOrder(1L);
        PurchaseOrder locked = repository.findByIdForUpdate(saved.id()).orElseThrow();
        locked.receive(TODAY.plusDays(4), 18, "2 本欠け", TODAY.plusDays(4));
        repository.update(locked);

        PurchaseOrder found = repository.findById(saved.id()).orElseThrow();
        assertThat(found.status()).isEqualTo(OrderStatus.RECEIVED);
        assertThat(found.version()).isEqualTo(saved.version() + 1);
        assertThat(found.arrival()).hasValueSatisfying(a -> {
            assertThat(a.arrivalDate()).isEqualTo(TODAY.plusDays(4));
            assertThat(a.quantity()).isEqualTo(18);
            assertThat(a.difference()).isEqualTo(-2);
            assertThat(a.note()).isEqualTo("2 本欠け");
        });
    }

    @Test
    void 一覧は入荷予定日の昇順_同じ日は発注の順() {
        PurchaseOrder later = repository.save(PurchaseOrder.place(1L, 7L, 10, TODAY, TODAY.plusDays(9), TERMS));
        PurchaseOrder first = newOrder(2L);
        PurchaseOrder second = newOrder(3L);

        var all = repository.findAll().stream().map(PurchaseOrder::id).toList();

        assertThat(all.indexOf(first.id())).isLessThan(all.indexOf(second.id()));
        assertThat(all.indexOf(second.id())).isLessThan(all.indexOf(later.id()));
    }
}
