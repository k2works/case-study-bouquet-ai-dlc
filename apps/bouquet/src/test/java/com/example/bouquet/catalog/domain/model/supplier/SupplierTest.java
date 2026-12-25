package com.example.bouquet.catalog.domain.model.supplier;

import com.example.bouquet.catalog.domain.model.DomainViolation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SupplierTest {

    @Test
    void 仕入先名があれば仕入先を登録できる() {
        Supplier supplier = Supplier.register("花市場", "03-0000-0000");

        assertThat(supplier.name().value()).isEqualTo("花市場");
        assertThat(supplier.contact()).isEqualTo("03-0000-0000");
        assertThat(supplier.id()).isNull();
    }

    @Test
    void 連絡先は省略できる() {
        assertThat(Supplier.register("花市場", null).contact()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " "})
    void 仕入先名が空なら登録できない(String name) {
        assertThatThrownBy(() -> Supplier.register(name, null))
                .isInstanceOfSatisfying(DomainViolation.class,
                        e -> assertThat(e.field()).isEqualTo("name"));
    }

    @Test
    void 仕入先名は100文字まで() {
        assertThat(Supplier.register("あ".repeat(100), null)).isNotNull();
        assertThatThrownBy(() -> Supplier.register("あ".repeat(101), null))
                .isInstanceOf(DomainViolation.class);
    }
}
