package com.example.bouquet.stock.domain.model.itemstock;

import com.example.bouquet.stock.domain.model.DomainViolation;
import com.example.bouquet.stock.domain.model.disposal.DisposalReason;
import com.example.bouquet.stock.domain.model.lot.Lot;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** ADR-0003 の例 1〜10 が正本。単品 A の品質維持日数は 3、今日は 2026-06-01。 */
class ItemStockTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 6, 1);
    private static final int SHELF_LIFE = 3;

    private static LocalDate d(int day) {
        return LocalDate.of(2026, 6, day);
    }

    private ItemStock stock = ItemStock.empty(new ItemStockId(1L));
    private long nextPurchaseOrder = 100;

    private void lot(int arrivalDay, int quantity) {
        stock.receive(nextPurchaseOrder++, d(arrivalDay), quantity, SHELF_LIFE);
    }

    private ReserveResult reserve(long orderId, int shipDay, int quantity) {
        return stock.reserve(orderId, d(shipDay), quantity, TODAY);
    }

    @ParameterizedTest(name = "出荷日 06-{0} に {1} を要求すると {2}")
    @CsvSource({
            "02, 10, true",   // 例 1: ちょうどは可
            "02, 11, false",  // 例 2: 使えるロットは 10
            "04, 10, true",   // 例 3: 期限の日は使える
            "05, 1, false",   // 例 4: 期限の翌日は使えない
    })
    void 例1から4_期限の日まで使え翌日から使えない(int shipDay, int quantity, boolean accepted) {
        lot(1, 10);

        assertThat(reserve(1, shipDay, quantity) instanceof ReserveResult.Accepted).isEqualTo(accepted);
    }

    @Test
    void 例5_同じ出荷日の既存の確保と合わせて判定する() {
        lot(1, 10);
        reserve(1, 2, 6);

        assertThat(reserve(2, 2, 5)).isInstanceOf(ReserveResult.Rejected.class);
    }

    @Test
    void 例6_既存の後日の確保も含めて判定し_拒否したら状態を変えない() {
        lot(1, 10);
        assertThat(reserve(1, 4, 8)).isInstanceOf(ReserveResult.Accepted.class);

        ReserveResult result = reserve(2, 2, 3);

        assertThat(result).isEqualTo(new ReserveResult.Rejected(d(4)));
        assertThat(stock.reservations()).hasSize(1);
    }

    @Test
    void 例7_発注済の入荷予定を数える() {
        stock.registerExpectedArrival(7L, d(3), 10, SHELF_LIFE);

        assertThat(reserve(1, 3, 10)).isInstanceOf(ReserveResult.Accepted.class);
    }

    @Test
    void 例8_期限の近いロットから使い新しいロットは長く使える() {
        lot(1, 10);
        lot(2, 5);

        assertThat(reserve(1, 5, 5)).isInstanceOf(ReserveResult.Accepted.class);
    }

    @Test
    void 例9_廃棄予定は期限を過ぎて残る数量で確保した分を含まない() {
        lot(1, 10);
        reserve(1, 2, 4);

        assertThat(stock.project(d(1), d(6)).day(d(5)).expiringQuantity()).isEqualTo(6);
    }

    @Test
    void 例10_確保の移動では自分の確保を二重に数えない() {
        lot(1, 10);
        reserve(1, 2, 4);

        assertThat(stock.move(1, d(4), TODAY)).isInstanceOf(ReserveResult.Accepted.class);
        assertThat(stock.reservations()).singleElement().satisfies(r -> assertThat(r.shipDate()).isEqualTo(d(4)));
    }

    @Test
    void 移動が拒否されたときは元の確保のままである() {
        lot(1, 10);
        reserve(1, 2, 4);

        assertThat(stock.move(1, d(5), TODAY)).isInstanceOf(ReserveResult.Rejected.class);
        assertThat(stock.reservations()).singleElement().satisfies(r -> assertThat(r.shipDate()).isEqualTo(d(2)));
    }

    @Test
    void 解放すると同じ在庫を別の受注が確保できる() {
        lot(1, 10);
        reserve(1, 2, 10);
        stock.release(1);

        assertThat(reserve(2, 2, 10)).isInstanceOf(ReserveResult.Accepted.class);
    }

    @Test
    void 解放するのはその受注の確保だけで_他の受注の確保は残る() {
        lot(1, 10);
        reserve(1, 2, 3);
        reserve(2, 2, 4);

        stock.release(1);

        assertThat(stock.reservations()).singleElement().satisfies(r -> assertThat(r.orderId()).isEqualTo(2));
    }

    @Test
    void 入荷するのはその発注の入荷予定だけで_他の発注の入荷予定は残る() {
        stock.registerExpectedArrival(7L, d(3), 10, SHELF_LIFE);
        stock.registerExpectedArrival(8L, d(4), 20, SHELF_LIFE);

        stock.receive(7L, d(3), 10, SHELF_LIFE);

        assertThat(stock.expectedArrivals()).singleElement()
                .satisfies(e -> assertThat(e.purchaseOrderId()).isEqualTo(8L));
        assertThat(stock.lots()).hasSize(1);
    }

    @Test
    void 同じ受注の確保は二重にできない() {
        lot(1, 10);
        reserve(1, 2, 1);

        assertThatThrownBy(() -> reserve(1, 3, 1)).isInstanceOf(DomainViolation.class);
    }

    @Test
    void 出荷日が今日より前なら確保できない() {
        lot(1, 10);

        assertThatThrownBy(() -> stock.reserve(1, d(1).minusDays(1), 1, TODAY)).isInstanceOf(DomainViolation.class);
    }

    @Test
    void 確保の数量は1以上() {
        lot(1, 10);

        assertThatThrownBy(() -> reserve(1, 2, 0)).isInstanceOf(DomainViolation.class);
    }

    @Test
    void 入荷すると入荷予定が実績のロットに置き換わる() {
        stock.registerExpectedArrival(7L, d(3), 10, SHELF_LIFE);

        stock.receive(7L, d(4), 8, SHELF_LIFE);

        assertThat(stock.expectedArrivals()).isEmpty();
        assertThat(stock.lots()).singleElement().satisfies(lot -> {
            assertThat(lot.quantity()).isEqualTo(8);
            assertThat(lot.expiryDate()).isEqualTo(d(7));
        });
    }

    @Test
    void 入荷が少なくて確保が不足に転じても入荷は拒否しない() {
        stock.registerExpectedArrival(7L, d(3), 10, SHELF_LIFE);
        reserve(1, 3, 10);

        stock.receive(7L, d(3), 6, SHELF_LIFE);

        assertThat(stock.project(d(1), d(4)).shortageDates()).containsExactly(d(3));
    }

    @Test
    void 廃棄するとロットの残りが減り廃棄が記録される() {
        stock = ItemStock.restore(new ItemStockId(1L), 0, java.util.List.of(new Lot(11L, d(1), d(4), 10)),
                java.util.List.of(), java.util.List.of(), java.util.List.of());

        stock.dispose(11L, 3, DisposalReason.DAMAGED, null, d(2));

        assertThat(stock.lots()).singleElement().satisfies(lot -> assertThat(lot.quantity()).isEqualTo(7));
        assertThat(stock.disposals()).singleElement().satisfies(disposal -> {
            assertThat(disposal.lotId()).isEqualTo(11L);
            assertThat(disposal.quantity()).isEqualTo(3);
            assertThat(disposal.reason()).isEqualTo(DisposalReason.DAMAGED);
            assertThat(disposal.disposedDate()).isEqualTo(d(2));
        });
    }

    @ParameterizedTest(name = "数量 {0} の廃棄は登録されない")
    @CsvSource({"11", "0", "-1"})
    void 廃棄の数量はロットの残り以下で1以上(int quantity) {
        stock = ItemStock.restore(new ItemStockId(1L), 0, java.util.List.of(new Lot(11L, d(1), d(4), 10)),
                java.util.List.of(), java.util.List.of(), java.util.List.of());

        assertThatThrownBy(() -> stock.dispose(11L, quantity, DisposalReason.DAMAGED, null, d(2)))
                .isInstanceOf(DomainViolation.class);
        assertThat(stock.lots().getFirst().quantity()).isEqualTo(10);
        assertThat(stock.disposals()).isEmpty();
    }

    @Test
    void 廃棄は残りと同じ数量でもできる() {
        stock = ItemStock.restore(new ItemStockId(1L), 0, java.util.List.of(new Lot(11L, d(1), d(4), 10)),
                java.util.List.of(), java.util.List.of(), java.util.List.of());

        stock.dispose(11L, 10, DisposalReason.EXPIRED, null, d(5));

        assertThat(stock.lots().getFirst().quantity()).isZero();
    }

    @Test
    void 理由がその他なら説明が必要() {
        stock = ItemStock.restore(new ItemStockId(1L), 0, java.util.List.of(new Lot(11L, d(1), d(4), 10)),
                java.util.List.of(), java.util.List.of(), java.util.List.of());

        assertThatThrownBy(() -> stock.dispose(11L, 3, DisposalReason.OTHER, " ", d(2)))
                .isInstanceOf(DomainViolation.class);
        stock.dispose(11L, 3, DisposalReason.OTHER, "水替えの失敗", d(2));
        assertThat(stock.disposals()).hasSize(1);
    }

    @Test
    void 理由は必須() {
        stock = ItemStock.restore(new ItemStockId(1L), 0, java.util.List.of(new Lot(11L, d(1), d(4), 10)),
                java.util.List.of(), java.util.List.of(), java.util.List.of());

        assertThatThrownBy(() -> stock.dispose(11L, 3, null, null, d(2))).isInstanceOf(DomainViolation.class);
    }

    @Test
    void 廃棄で確保が不足に転じても廃棄は拒否しない() {
        stock = ItemStock.restore(new ItemStockId(1L), 0, java.util.List.of(new Lot(11L, d(1), d(4), 10)),
                java.util.List.of(), java.util.List.of(), java.util.List.of());
        stock.reserve(1, d(3), 8, TODAY);

        stock.dispose(11L, 5, DisposalReason.DAMAGED, null, d(2));

        assertThat(stock.project(d(1), d(4)).shortageDates()).containsExactly(d(3));
    }

    @Test
    void 存在しないロットは廃棄できない() {
        assertThatThrownBy(() -> stock.dispose(99L, 1, DisposalReason.DAMAGED, null, d(2)))
                .isInstanceOf(DomainViolation.class);
    }

    @Test
    void ロットの期限は入荷の時点で確定する() {
        lot(1, 10);

        assertThat(stock.lots().getFirst().expiryDate()).isEqualTo(d(4));
    }

    @Test
    void 入荷予定の期限は_単品の現在の品質維持日数に合わせられる() {
        // 発注時は 3 日。入荷までに単品の品質維持日数が 5 日に更新された
        stock.registerExpectedArrival(200, d(3), 10, SHELF_LIFE);
        assertThat(stock.expectedArrivals().get(0).expiryDate()).isEqualTo(d(6));

        stock.alignExpectedArrivals(5);

        assertThat(stock.expectedArrivals()).hasSize(1);
        assertThat(stock.expectedArrivals().get(0).expiryDate()).isEqualTo(d(8));
        assertThat(stock.expectedArrivals().get(0).quantity()).isEqualTo(10);
        assertThat(stock.expectedArrivals().get(0).purchaseOrderId()).isEqualTo(200);
    }

    @Test
    void 品質維持日数に合わせても_すでにあるロットの期限は変わらない() {
        lot(1, 10);
        stock.registerExpectedArrival(200, d(3), 10, SHELF_LIFE);

        stock.alignExpectedArrivals(30);

        assertThat(stock.lots()).singleElement().satisfies(l -> assertThat(l.expiryDate()).isEqualTo(d(4)));
    }

    @Test
    void 受注の確保を除いた在庫推移を求められ_確保そのものは変わらない() {
        lot(1, 10);
        reserve(1, 2, 4);
        reserve(2, 2, 3);

        var with = stock.project(d(1), d(3));
        var without = stock.projectWithout(1, d(1), d(3));

        assertThat(with.day(d(2)).projectedQuantity()).isEqualTo(3);
        assertThat(without.day(d(2)).projectedQuantity()).isEqualTo(7);
        assertThat(without.day(d(2)).reservedQuantity()).isEqualTo(3);
        assertThat(stock.reservations()).hasSize(2);
    }

    @Test
    void 確保のない受注を除いても_推移は変わらない() {
        lot(1, 10);
        reserve(1, 2, 4);

        assertThat(stock.projectWithout(99, d(1), d(3))).isEqualTo(stock.project(d(1), d(3)));
    }
}
