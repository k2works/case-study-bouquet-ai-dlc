package com.example.bouquet.catalog.domain.model.item;

import com.example.bouquet.catalog.domain.model.DomainViolation;
import com.example.bouquet.catalog.domain.model.supplier.SupplierId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ItemTest {

    private static final SupplierId SUPPLIER = new SupplierId(1L);

    @Test
    void すべての属性が正しければ単品を登録できる() {
        Item item = Item.register("バラ", 7, 10, 2, SUPPLIER);

        assertThat(item.name().value()).isEqualTo("バラ");
        assertThat(item.shelfLifeDays().value()).isEqualTo(7);
        assertThat(item.purchaseUnit().value()).isEqualTo(10);
        assertThat(item.leadTimeDays().value()).isEqualTo(2);
        assertThat(item.supplierId()).isEqualTo(SUPPLIER);
        assertThat(item.id()).isNull();
    }

    @Test
    void 数量の属性は下限の1で登録できる() {
        Item item = Item.register("カスミ草", 1, 1, 1, SUPPLIER);

        assertThat(item.shelfLifeDays().value()).isEqualTo(1);
    }

    @Test
    void 単品名の前後の空白は除かれる() {
        assertThat(Item.register(" バラ ", 7, 10, 2, SUPPLIER).name().value()).isEqualTo("バラ");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  ", "\u3000"})
    void 単品名が空なら登録できない(String name) {
        assertThatThrownBy(() -> Item.register(name, 7, 10, 2, SUPPLIER))
                .isInstanceOfSatisfying(DomainViolation.class,
                        e -> assertThat(e.field()).isEqualTo("name"));
    }

    @Test
    void 単品名がnullなら登録できない() {
        assertThatThrownBy(() -> Item.register(null, 7, 10, 2, SUPPLIER))
                .isInstanceOf(DomainViolation.class);
    }

    @Test
    void 単品名は100文字まで() {
        assertThat(Item.register("あ".repeat(100), 7, 10, 2, SUPPLIER)).isNotNull();
        assertThatThrownBy(() -> Item.register("あ".repeat(101), 7, 10, 2, SUPPLIER))
                .isInstanceOf(DomainViolation.class);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void 品質維持日数が1未満なら登録できない(int value) {
        assertThatThrownBy(() -> Item.register("バラ", value, 10, 2, SUPPLIER))
                .isInstanceOfSatisfying(DomainViolation.class,
                        e -> assertThat(e.field()).isEqualTo("shelfLifeDays"));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void 購入単位が1未満なら登録できない(int value) {
        assertThatThrownBy(() -> Item.register("バラ", 7, value, 2, SUPPLIER))
                .isInstanceOfSatisfying(DomainViolation.class,
                        e -> assertThat(e.field()).isEqualTo("purchaseUnit"));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void リードタイムが1未満なら登録できない(int value) {
        assertThatThrownBy(() -> Item.register("バラ", 7, 10, value, SUPPLIER))
                .isInstanceOfSatisfying(DomainViolation.class,
                        e -> assertThat(e.field()).isEqualTo("leadTimeDays"));
    }

    @Test
    void 仕入先がなければ登録できない() {
        assertThatThrownBy(() -> Item.register("バラ", 7, 10, 2, null))
                .isInstanceOfSatisfying(DomainViolation.class,
                        e -> assertThat(e.field()).isEqualTo("supplierId"));
    }

    @Test
    void 更新するとIDを保ったまま属性が新しい値になる() {
        Item registered = Item.register("バラ", 7, 10, 2, SUPPLIER).withId(new ItemId(5L));
        SupplierId other = new SupplierId(9L);

        Item updated = registered.update("赤バラ", 5, 20, 3, other);

        assertThat(updated.id()).isEqualTo(new ItemId(5L));
        assertThat(updated.name().value()).isEqualTo("赤バラ");
        assertThat(updated.shelfLifeDays().value()).isEqualTo(5);
        assertThat(updated.purchaseUnit().value()).isEqualTo(20);
        assertThat(updated.leadTimeDays().value()).isEqualTo(3);
        assertThat(updated.supplierId()).isEqualTo(other);
    }

    @Test
    void 更新しても元の単品は変わらない() {
        Item registered = Item.register("バラ", 7, 10, 2, SUPPLIER).withId(new ItemId(5L));

        registered.update("赤バラ", 5, 20, 3, SUPPLIER);

        assertThat(registered.name().value()).isEqualTo("バラ");
        assertThat(registered.shelfLifeDays().value()).isEqualTo(7);
    }

    @Test
    void 更新も登録と同じ検査を通る() {
        Item registered = Item.register("バラ", 7, 10, 2, SUPPLIER).withId(new ItemId(5L));

        assertThatThrownBy(() -> registered.update(" ", 7, 10, 2, SUPPLIER))
                .isInstanceOfSatisfying(DomainViolation.class, e -> assertThat(e.field()).isEqualTo("name"));
        assertThatThrownBy(() -> registered.update("バラ", 0, 10, 2, SUPPLIER))
                .isInstanceOfSatisfying(DomainViolation.class, e -> assertThat(e.field()).isEqualTo("shelfLifeDays"));
        assertThatThrownBy(() -> registered.update("バラ", 7, 10, 2, null))
                .isInstanceOfSatisfying(DomainViolation.class, e -> assertThat(e.field()).isEqualTo("supplierId"));
    }
}
