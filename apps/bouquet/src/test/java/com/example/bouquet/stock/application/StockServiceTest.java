package com.example.bouquet.stock.application;

import com.example.bouquet.catalog.application.CatalogService;
import com.example.bouquet.stock.domain.model.DomainViolation;
import com.example.bouquet.stock.domain.model.disposal.DisposalReason;
import com.example.bouquet.stock.domain.model.itemstock.ItemStockId;
import com.example.bouquet.stock.domain.model.itemstock.ItemStockRepository;
import com.example.bouquet.stock.application.StockService.Outcome;
import com.example.bouquet.stock.application.StockService.ReservationLine;
import com.example.bouquet.stock.application.StockService.StockViolation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 在庫の契約の結合テスト（H2）。同じトランザクションで動き、テスト終了でロールバックされる。今日は 2026-06-01。 */
@SpringBootTest
@Transactional
class StockServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 6, 1);

    @MockitoBean
    Clock clock;

    @Autowired
    StockService stock;
    @Autowired
    CatalogService catalog;
    @Autowired
    ItemStockRepository stocks;

    private long roseId;
    private long babysBreathId;

    private static LocalDate d(int day) {
        return LocalDate.of(2026, 6, day);
    }

    @BeforeEach
    void setUp() {
        org.mockito.Mockito.when(clock.instant()).thenReturn(Instant.parse("2026-06-01T00:00:00Z"));
        org.mockito.Mockito.when(clock.getZone()).thenReturn(ZoneId.of("UTC"));
        long supplier = catalog.registerSupplier("在庫サービス試験の仕入先", null).id().value();
        roseId = catalog.registerItem("在庫試験のバラ", 3, 10, 2, supplier).id().value();
        babysBreathId = catalog.registerItem("在庫試験のカスミ草", 3, 10, 2, supplier).id().value();
    }

    @Test
    void 入荷すると品質維持日数から期限が決まり在庫が増える() {
        stock.receive(501L, roseId, d(1), 10);

        var lot = stocks.load(new ItemStockId(roseId)).lots().getFirst();
        assertThat(lot.expiryDate()).isEqualTo(d(4));
        assertThat(lot.quantity()).isEqualTo(10);
    }

    @Test
    void 入荷予定を登録すると在庫推移の入荷予定に出る() {
        stock.registerExpectedArrival(501L, roseId, d(3), 10);

        var projection = stock.projection(roseId, d(1), d(4));

        assertThat(projection.day(d(3)).arrivalQuantity()).isEqualTo(10);
        assertThat(projection.day(d(3)).projectedQuantity()).isEqualTo(10);
    }

    @Test
    void 複数の単品を確保して_足りなければ全部取り消す() {
        stock.receive(501L, roseId, d(1), 10);
        stock.receive(502L, babysBreathId, d(1), 1);

        Outcome outcome = stock.reserve(1L, d(2),
                List.of(new ReservationLine(roseId, 3), new ReservationLine(babysBreathId, 2)));

        assertThat(outcome).isEqualTo(new Outcome.Rejected(babysBreathId, d(2)));
        assertThat(stocks.load(new ItemStockId(roseId)).reservations()).isEmpty();
        assertThat(stocks.load(new ItemStockId(babysBreathId)).reservations()).isEmpty();
    }

    @Test
    void 複数の単品がすべて足りれば全部確保する() {
        stock.receive(501L, roseId, d(1), 10);
        stock.receive(502L, babysBreathId, d(1), 5);

        Outcome outcome = stock.reserve(1L, d(2),
                List.of(new ReservationLine(babysBreathId, 2), new ReservationLine(roseId, 3)));

        assertThat(outcome).isEqualTo(new Outcome.Accepted());
        assertThat(stocks.load(new ItemStockId(roseId)).reservations()).hasSize(1);
        assertThat(stocks.load(new ItemStockId(babysBreathId)).reservations()).hasSize(1);
    }

    @Test
    void 確保を解放すると別の受注が確保できる() {
        stock.receive(501L, roseId, d(1), 10);
        stock.reserve(1L, d(2), List.of(new ReservationLine(roseId, 10)));
        stock.release(1L, List.of(roseId));

        assertThat(stock.reserve(2L, d(2), List.of(new ReservationLine(roseId, 10))))
                .isEqualTo(new Outcome.Accepted());
    }

    @Test
    void 確保を移動する_失敗したら元のまま() {
        stock.receive(501L, roseId, d(1), 10);
        stock.reserve(1L, d(2), List.of(new ReservationLine(roseId, 4)));

        assertThat(stock.move(1L, d(4), List.of(roseId))).isEqualTo(new Outcome.Accepted());
        assertThat(stock.move(1L, d(5), List.of(roseId))).isInstanceOf(Outcome.Rejected.class);
        assertThat(stocks.load(new ItemStockId(roseId)).reservations().getFirst().shipDate()).isEqualTo(d(4));
    }

    @Test
    void 廃棄を登録するとロットの残りが減る() {
        stock.receive(501L, roseId, d(1), 10);
        long lotId = stocks.load(new ItemStockId(roseId)).lots().getFirst().id();

        stock.dispose(roseId, lotId, 3, DisposalReason.DAMAGED, null);

        assertThat(stocks.load(new ItemStockId(roseId)).lots().getFirst().quantity()).isEqualTo(7);
        assertThat(stocks.load(new ItemStockId(roseId)).disposals().getFirst().disposedDate()).isEqualTo(TODAY);
    }

    @Test
    void 登録されていない単品は扱えない() {
        assertThatThrownBy(() -> stock.receive(501L, 987654L, d(1), 10)).isInstanceOf(StockViolation.class);
        assertThatThrownBy(() -> stock.reserve(1L, d(2), List.of(new ReservationLine(987654L, 1))))
                .isInstanceOf(StockViolation.class).extracting("field").isEqualTo("itemId");
        assertThatThrownBy(() -> stock.release(1L, List.of(987654L))).isInstanceOf(StockViolation.class);
        assertThatThrownBy(() -> stock.move(1L, d(2), List.of(987654L))).isInstanceOf(StockViolation.class);
    }

    @Test
    void 発注から呼ぶ操作の違反は_契約の例外として項目名つきで返す() {
        stock.registerExpectedArrival(601L, roseId, d(5), 20);

        assertThatThrownBy(() -> stock.registerExpectedArrival(601L, roseId, d(6), 20))
                .isInstanceOf(StockViolation.class)
                .satisfies(e -> {
                    assertThat(((StockViolation) e).field()).isEqualTo("purchaseOrderId");
                    assertThat(e).hasMessage("この発注の入荷予定はすでにあります");
                });
    }

    @Test
    void 同じ単品を二度指定した確保は受け付けない() {
        assertThatThrownBy(() -> stock.reserve(1L, d(2),
                List.of(new ReservationLine(roseId, 1), new ReservationLine(roseId, 1))))
                .isInstanceOf(StockViolation.class).extracting("field").isEqualTo("lines");
    }

    @Test
    void 単品の在庫推移は単品名を添えて求める() {
        stock.receive(501L, roseId, d(1), 10);

        StockService.ItemProjection projection = stock.projectionOf(roseId, d(1), d(3));

        assertThat(projection.itemId()).isEqualTo(roseId);
        assertThat(projection.itemName()).isEqualTo("在庫試験のバラ");
        assertThat(projection.projection().day(d(2)).projectedQuantity()).isEqualTo(10);
        assertThatThrownBy(() -> stock.projectionOf(987654L, d(1), d(3))).isInstanceOf(DomainViolation.class);
    }

    @Test
    void すべての単品の在庫推移を求める() {
        stock.receive(501L, roseId, d(1), 10);

        var all = stock.projectAll(d(1), d(3));

        assertThat(all).extracting(StockService.ItemProjection::itemId).contains(roseId, babysBreathId);
        assertThat(all.stream().filter(p -> p.itemId() == roseId).findFirst().orElseThrow()
                .projection().day(d(2)).projectedQuantity()).isEqualTo(10);
    }

    @Test
    void 出荷の消し込みは全部の単品を減らし確保を消す() {
        stock.receive(601L, roseId, d(1), 10);
        stock.receive(602L, babysBreathId, d(1), 10);
        stock.reserve(70L, d(1), List.of(new ReservationLine(roseId, 3), new ReservationLine(babysBreathId, 2)));

        var outcome = stock.consume(70L, List.of(roseId, babysBreathId));

        assertThat(outcome).isInstanceOf(StockService.ConsumeOutcome.Consumed.class);
        assertThat(stocks.load(new ItemStockId(roseId)).lots().getFirst().quantity()).isEqualTo(7);
        assertThat(stocks.load(new ItemStockId(babysBreathId)).lots().getFirst().quantity()).isEqualTo(8);
        assertThat(stocks.load(new ItemStockId(roseId)).reservations()).isEmpty();
    }

    @Test
    void 出荷の消し込みで一つでも足りなければ何も変えず足りない単品を返す() {
        stock.receive(603L, roseId, d(1), 10);
        stock.receive(604L, babysBreathId, d(1), 2);
        stock.reserve(71L, d(1), List.of(new ReservationLine(roseId, 3), new ReservationLine(babysBreathId, 2)));
        // 廃棄で実在庫が減っても、確保は残る
        long lot = stocks.load(new ItemStockId(babysBreathId)).lots().getFirst().id();
        stock.dispose(babysBreathId, lot, 1, DisposalReason.DAMAGED, "");

        var outcome = stock.consume(71L, List.of(roseId, babysBreathId));

        assertThat(outcome).isEqualTo(new StockService.ConsumeOutcome.Insufficient(babysBreathId, 1, 2));
        assertThat(stocks.load(new ItemStockId(roseId)).lots().getFirst().quantity()).isEqualTo(10);
        assertThat(stocks.load(new ItemStockId(roseId)).reservations()).hasSize(1);
    }

    @Test
    void 確保のない受注の消し込みは_例外にせず_確保がないという結果を返す() {
        stock.receive(605L, roseId, d(1), 10);

        assertThat(stock.consume(72L, List.of(roseId))).isInstanceOf(StockService.ConsumeOutcome.NotReserved.class);
    }

    @Test
    void 単品ごとの今日使える数量を返す() {
        stock.receive(606L, roseId, d(1), 10);

        assertThat(stock.usableQuantities(List.of(roseId, babysBreathId)))
                .containsEntry(roseId, 10).containsEntry(babysBreathId, 0);
    }

    @Test
    void 確保の移動を試算できる_保存せず_足りるときと足りないときで結果が分かれる() {
        stock.receive(501L, roseId, d(1), 10);
        stock.reserve(1L, d(2), List.of(new ReservationLine(roseId, 3)));

        assertThat(stock.previewMove(1L, d(3), List.of(roseId))).isEqualTo(new Outcome.Accepted());
        assertThat(stock.previewMove(1L, d(5), List.of(roseId))).isInstanceOf(Outcome.Rejected.class);
        // 試算は保存しない
        assertThat(stocks.load(new ItemStockId(roseId)).reservations()).singleElement()
                .satisfies(r -> assertThat(r.shipDate()).isEqualTo(d(2)));
    }

    @Test
    void 受注の確保を除いた在庫推移を単品名つきで求められる() {
        stock.receive(501L, roseId, d(1), 10);
        stock.reserve(1L, d(2), List.of(new ReservationLine(roseId, 3)));

        var projection = stock.projectionWithout(1L, roseId, d(1), d(3));

        assertThat(projection.itemName()).isEqualTo("在庫試験のバラ");
        assertThat(projection.projection().day(d(2)).projectedQuantity()).isEqualTo(10);
    }
}
