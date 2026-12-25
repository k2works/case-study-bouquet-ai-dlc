package com.example.bouquet.stock.adapter.persistence;

import com.example.bouquet.stock.domain.model.disposal.DisposalReason;
import com.example.bouquet.stock.domain.model.itemstock.ItemStock;
import com.example.bouquet.stock.domain.model.itemstock.ItemStockId;
import com.example.bouquet.stock.domain.model.itemstock.ItemStockRepository;
import com.example.bouquet.stock.domain.model.itemstock.ReserveResult;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.boot.test.autoconfigure.MybatisTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 結合テスト（H2。PostgreSQL 互換モード）。マイグレーション（V1・V2）が適用された DB に対して実行する。
 * 各テストは、テスト終了でロールバックされる。
 */
@MybatisTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(MyBatisItemStockRepository.class)
class ItemStockRepositoryTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 6, 1);
    private static final ItemStockId ITEM = new ItemStockId(9001L);

    @Autowired
    ItemStockRepository repository;
    @Autowired
    ItemStockMapper mapper;

    private static LocalDate d(int day) {
        return LocalDate.of(2026, 6, day);
    }

    @Test
    void 行がなければ空の在庫計画を作ってロックする() {
        ItemStock stock = repository.lock(ITEM);

        assertThat(stock.id()).isEqualTo(ITEM);
        assertThat(stock.lots()).isEmpty();
        assertThat(repository.lock(ITEM).id()).isEqualTo(ITEM);
    }

    @Test
    void ロックなしの読み込みは行がなくても空の在庫計画を返す() {
        assertThat(repository.load(new ItemStockId(9999L)).lots()).isEmpty();
    }

    @Test
    void 入荷予定と確保を保存して読み直せる() {
        ItemStock stock = repository.lock(ITEM);
        stock.registerExpectedArrival(501L, d(3), 10, 3);
        stock.receive(502L, d(1), 10, 3);
        assertThat(stock.reserve(1L, d(2), 4, TODAY)).isInstanceOf(ReserveResult.Accepted.class);
        repository.save(stock);

        ItemStock reloaded = repository.load(ITEM);

        assertThat(reloaded.lots()).singleElement().satisfies(lot -> {
            assertThat(lot.id()).isNotNull();
            assertThat(lot.arrivalDate()).isEqualTo(d(1));
            assertThat(lot.expiryDate()).isEqualTo(d(4));
            assertThat(lot.quantity()).isEqualTo(10);
        });
        assertThat(reloaded.expectedArrivals()).singleElement().satisfies(e -> {
            assertThat(e.purchaseOrderId()).isEqualTo(501L);
            assertThat(e.expectedDate()).isEqualTo(d(3));
            assertThat(e.shelfLifeDays()).isEqualTo(3);
        });
        assertThat(reloaded.reservations()).singleElement().satisfies(r -> {
            assertThat(r.orderId()).isEqualTo(1L);
            assertThat(r.shipDate()).isEqualTo(d(2));
            assertThat(r.quantity()).isEqualTo(4);
        });
    }

    @Test
    void 入荷すると入荷予定が消えてロットが増える() {
        ItemStock stock = repository.lock(ITEM);
        stock.registerExpectedArrival(501L, d(3), 10, 3);
        repository.save(stock);

        ItemStock again = repository.lock(ITEM);
        again.receive(501L, d(3), 8, 3);
        repository.save(again);

        ItemStock reloaded = repository.load(ITEM);
        assertThat(reloaded.expectedArrivals()).isEmpty();
        assertThat(reloaded.lots()).singleElement().satisfies(lot -> assertThat(lot.quantity()).isEqualTo(8));
    }

    @Test
    void 確保の解放と移動が保存される() {
        ItemStock stock = repository.lock(ITEM);
        stock.receive(502L, d(1), 10, 3);
        stock.reserve(1L, d(2), 4, TODAY);
        stock.reserve(2L, d(2), 3, TODAY);
        repository.save(stock);

        ItemStock again = repository.lock(ITEM);
        again.release(2L);
        again.move(1L, d(4), TODAY);
        repository.save(again);

        ItemStock reloaded = repository.load(ITEM);
        assertThat(reloaded.reservations()).singleElement().satisfies(r -> {
            assertThat(r.orderId()).isEqualTo(1L);
            assertThat(r.shipDate()).isEqualTo(d(4));
        });
    }

    @Test
    void 廃棄はロットの残りを減らし_廃棄の記録を残す() {
        ItemStock stock = repository.lock(ITEM);
        stock.receive(502L, d(1), 10, 3);
        repository.save(stock);

        ItemStock again = repository.lock(ITEM);
        long lotId = again.lots().getFirst().id();
        again.dispose(lotId, 3, DisposalReason.DAMAGED, null, d(2));
        repository.save(again);

        ItemStock reloaded = repository.load(ITEM);
        assertThat(reloaded.lots()).singleElement().satisfies(lot -> assertThat(lot.quantity()).isEqualTo(7));
        assertThat(reloaded.disposals()).singleElement().satisfies(disposal -> {
            assertThat(disposal.lotId()).isEqualTo(lotId);
            assertThat(disposal.quantity()).isEqualTo(3);
            assertThat(disposal.reason()).isEqualTo(DisposalReason.DAMAGED);
            assertThat(disposal.disposedDate()).isEqualTo(d(2));
        });
    }

    @Test
    void 保存のたびにバージョンが上がる() {
        ItemStock stock = repository.lock(ITEM);
        long before = stock.version();
        stock.receive(502L, d(1), 10, 3);
        repository.save(stock);

        assertThat(repository.load(ITEM).version()).isEqualTo(before + 1);
    }

    @Test
    void 在庫計画のない単品にはロットを入れられない() {
        assertThatThrownBy(() -> mapper.insertLot(8888L, d(1), d(4), 1))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void ロットの残りは負にできない() {
        repository.lock(ITEM);

        assertThatThrownBy(() -> mapper.insertLot(ITEM.value(), d(1), d(4), -1))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void 期限は入荷日より前にできない() {
        repository.lock(ITEM);

        assertThatThrownBy(() -> mapper.insertLot(ITEM.value(), d(4), d(1), 1))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void 同じ受注と単品の確保は二重に入れられない() {
        repository.lock(ITEM);
        mapper.insertReservation(ITEM.value(), 1L, d(2), 1);

        assertThatThrownBy(() -> mapper.insertReservation(ITEM.value(), 1L, d(3), 1))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void 同じ発注の入荷予定は二重に入れられない() {
        repository.lock(ITEM);
        mapper.insertExpectedArrival(ITEM.value(), 501L, d(3), 10, 3);

        assertThatThrownBy(() -> mapper.insertExpectedArrival(ITEM.value(), 501L, d(4), 10, 3))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void 理由がその他なら説明がないと廃棄を入れられない() {
        ItemStock stock = repository.lock(ITEM);
        stock.receive(502L, d(1), 10, 3);
        repository.save(stock);
        long lotId = repository.lock(ITEM).lots().getFirst().id();

        assertThatThrownBy(() -> mapper.insertDisposal(ITEM.value(), lotId, 1, "OTHER", null, d(2)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void 廃棄は存在しないロットを指せない() {
        repository.lock(ITEM);

        assertThatThrownBy(() -> mapper.insertDisposal(ITEM.value(), 777777L, 1, "DAMAGED", null, d(2)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
