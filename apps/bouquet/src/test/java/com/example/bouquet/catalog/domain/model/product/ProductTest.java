package com.example.bouquet.catalog.domain.model.product;

import com.example.bouquet.catalog.domain.model.DomainViolation;
import com.example.bouquet.catalog.domain.model.item.ItemId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProductTest {

    private static final ItemId ROSE = new ItemId(1L);
    private static final ItemId BABYS_BREATH = new ItemId(2L);

    @Test
    void 名前と価格と構成があれば商品を登録できる() {
        Product product = Product.register("バラの花束", 3000,
                List.of(new CompositionLine(ROSE, 5), new CompositionLine(BABYS_BREATH, 2)));

        assertThat(product.name().value()).isEqualTo("バラの花束");
        assertThat(product.price().value()).isEqualTo(3000);
        assertThat(product.composition()).hasSize(2);
        assertThat(product.id()).isNull();
    }

    @Test
    void 価格は0円から登録できる() {
        assertThat(Product.register("無料", 0, List.of(new CompositionLine(ROSE, 1)))).isNotNull();
    }

    @Test
    void 価格が負なら登録できない() {
        assertThatThrownBy(() -> Product.register("花束", -1, List.of(new CompositionLine(ROSE, 1))))
                .isInstanceOfSatisfying(DomainViolation.class,
                        e -> assertThat(e.field()).isEqualTo("price"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " "})
    void 商品名が空なら登録できない(String name) {
        assertThatThrownBy(() -> Product.register(name, 1000, List.of(new CompositionLine(ROSE, 1))))
                .isInstanceOfSatisfying(DomainViolation.class,
                        e -> assertThat(e.field()).isEqualTo("name"));
    }

    @Test
    void 構成が空なら登録できない() {
        assertThatThrownBy(() -> Product.register("花束", 1000, List.of()))
                .isInstanceOfSatisfying(DomainViolation.class,
                        e -> assertThat(e.field()).isEqualTo("composition"));
    }

    @Test
    void 構成がnullなら登録できない() {
        assertThatThrownBy(() -> Product.register("花束", 1000, null))
                .isInstanceOf(DomainViolation.class);
    }

    @Test
    void 構成に同じ単品が重複していれば登録できない() {
        assertThatThrownBy(() -> Product.register("花束", 1000,
                List.of(new CompositionLine(ROSE, 3), new CompositionLine(ROSE, 2))))
                .isInstanceOfSatisfying(DomainViolation.class,
                        e -> assertThat(e.field()).isEqualTo("composition"));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void 構成の数量が1未満なら登録できない(int quantity) {
        assertThatThrownBy(() -> new CompositionLine(ROSE, quantity))
                .isInstanceOfSatisfying(DomainViolation.class,
                        e -> assertThat(e.field()).isEqualTo("quantity"));
    }

    @Test
    void 構成は外から変更できない() {
        Product product = Product.register("花束", 1000, List.of(new CompositionLine(ROSE, 1)));

        assertThatThrownBy(() -> product.composition().add(new CompositionLine(BABYS_BREATH, 1)))
                .isInstanceOf(UnsupportedOperationException.class);
    }
}
