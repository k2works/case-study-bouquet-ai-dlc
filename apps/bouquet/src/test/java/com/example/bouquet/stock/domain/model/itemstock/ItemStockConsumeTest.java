package com.example.bouquet.stock.domain.model.itemstock;

import com.example.bouquet.stock.domain.model.DomainViolation;
import com.example.bouquet.stock.domain.model.lot.Lot;
import com.example.bouquet.stock.domain.model.reservation.Reservation;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 出荷で消し込む（ADR-0003 確認 3）。今日は 2026-06-01。 */
class ItemStockConsumeTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 6, 1);

    private static LocalDate d(int day) {
        return LocalDate.of(2026, 6, day);
    }

    private final ItemStock stock = ItemStock.empty(new ItemStockId(1L));
    private long nextPurchaseOrder = 100;

    private void lot(int arrivalDay, int quantity, int shelfLifeDays) {
        stock.receive(nextPurchaseOrder++, d(arrivalDay), quantity, shelfLifeDays);
    }

    private int remaining(int expiryDay) {
        return stock.lots().stream().filter(l -> l.expiryDate().equals(d(expiryDay)))
                .mapToInt(l -> l.quantity()).sum();
    }

    @Test
    void 品質維持期限の近いロットから減らす() {
        lot(1, 5, 10);  // 期限 06-11
        lot(1, 5, 3);   // 期限 06-04
        stock.reserve(1, d(2), 6, TODAY);

        ConsumeResult result = stock.consume(1, TODAY);

        assertThat(result).isInstanceOf(ConsumeResult.Consumed.class);
        assertThat(remaining(4)).isZero();
        assertThat(remaining(11)).isEqualTo(4);
    }

    @Test
    void 消し込むと確保が消える() {
        lot(1, 5, 3);
        stock.reserve(1, d(2), 2, TODAY);
        stock.reserve(2, d(2), 1, TODAY);

        stock.consume(1, TODAY);

        assertThat(stock.reservations()).extracting(r -> r.orderId()).containsExactly(2L);
    }

    @Test
    void 実在庫が足りなければ何も変えず足りない数を返す() {
        // 廃棄で実在庫が 2 に減った後も、確保（3）は拒否されずに残る（Bolt 2 の決定）
        ItemStock damaged = ItemStock.restore(new ItemStockId(1L), 0, List.of(new Lot(1L, d(1), d(4), 2)),
                List.of(), List.of(new Reservation(1, d(2), 3)), List.of());

        ConsumeResult result = damaged.consume(1, TODAY);

        assertThat(result).isEqualTo(new ConsumeResult.Insufficient(2, 3));
        assertThat(damaged.lots()).extracting(Lot::quantity).containsExactly(2);
        assertThat(damaged.reservations()).hasSize(1);
    }

    @Test
    void 今日まだ入荷していないロットは使わない() {
        lot(3, 10, 3);
        stock.reserve(1, d(3), 5, TODAY);

        ConsumeResult result = stock.consume(1, TODAY);

        assertThat(result).isEqualTo(new ConsumeResult.Insufficient(0, 5));
        assertThat(remaining(6)).isEqualTo(10);
    }

    @Test
    void 確保がなければ消し込めない() {
        lot(1, 5, 3);

        assertThatThrownBy(() -> stock.consume(9, TODAY)).isInstanceOf(DomainViolation.class);
    }

    @Test
    void 今日使えるロットの合計を返す_未入荷と期限切れは含めない() {
        lot(1, 5, 3);   // 使える
        lot(3, 10, 3);  // 未入荷
        ItemStock expired = ItemStock.restore(new ItemStockId(2L), 0,
                List.of(new Lot(1L, d(1).minusDays(5), d(1).minusDays(1), 7), new Lot(2L, d(1), d(4), 4)),
                List.of(), List.of(), List.of());

        assertThat(stock.usableQuantity(TODAY)).isEqualTo(5);
        assertThat(expired.usableQuantity(TODAY)).isEqualTo(4);
    }

    @Test
    void 期限が今日ちょうどのロットは使える() {
        lot(1, 5, 9);   // 期限 06-10。TODAY が 06-10 なら、今日ちょうど
        stock.reserve(1, d(2), 5, TODAY);

        assertThat(stock.consume(1, d(10))).isInstanceOf(ConsumeResult.Consumed.class);
    }

    @Test
    void 使える数量が確保とちょうど同じなら_消し込める() {
        lot(1, 4, 10);
        stock.reserve(1, d(2), 4, TODAY);

        assertThat(stock.consume(1, TODAY)).isInstanceOf(ConsumeResult.Consumed.class);
        assertThat(stock.usableQuantity(TODAY)).isZero();
    }
}
