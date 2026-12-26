package com.example.bouquet.stock.domain.model.itemstock;

import com.example.bouquet.stock.domain.model.lot.Lot;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** 消し込みの性質。消し込めたなら、使えるロットの合計は確保の数量だけ減り、どのロットも負にならない。 */
class ItemStockConsumePropertyTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 6, 1);

    record Spec(int quantity, int shelfLife) {
    }

    @Provide
    Arbitrary<List<Spec>> lots() {
        return Arbitraries.integers().between(1, 20).flatMap(q ->
                Arbitraries.integers().between(1, 6).map(shelf -> new Spec(q, shelf))).list().ofMinSize(1).ofMaxSize(6);
    }

    private static int total(ItemStock stock) {
        return stock.lots().stream().mapToInt(Lot::quantity).sum();
    }

    @Property
    void 消し込めたなら合計は確保の数量だけ減り_どのロットも負にならない(@ForAll("lots") List<Spec> specs,
                                                  @ForAll("quantities") int quantity) {
        ItemStock stock = ItemStock.empty(new ItemStockId(1L));
        long po = 1;
        for (Spec s : specs) {
            stock.receive(po++, TODAY, s.quantity(), s.shelfLife());
        }
        int before = total(stock);
        if (!(stock.reserve(1, TODAY, quantity, TODAY) instanceof ReserveResult.Accepted)) {
            return;
        }

        ConsumeResult result = stock.consume(1, TODAY);

        assertThat(result).isInstanceOf(ConsumeResult.Consumed.class);
        assertThat(total(stock)).isEqualTo(before - quantity);
        assertThat(stock.lots()).allSatisfy(l -> assertThat(l.quantity()).isGreaterThanOrEqualTo(0));
        assertThat(stock.reservations()).isEmpty();
    }

    @Provide
    Arbitrary<Integer> quantities() {
        return Arbitraries.integers().between(1, 40);
    }
}
