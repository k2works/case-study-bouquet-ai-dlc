package com.example.bouquet.customer.domain.model.customer;

import com.example.bouquet.customer.domain.model.DomainViolation;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CustomerTest {

    @Test
    void 氏名の前後の空白は取り除かれる() {
        assertThat(new CustomerName("  花子 ").value()).isEqualTo("花子");
    }

    @Test
    void 氏名が空_空白だけ_nullなら登録できない() {
        for (String blank : new String[]{"", "   ", null}) {
            assertThatThrownBy(() -> new CustomerName(blank)).isInstanceOf(DomainViolation.class)
                    .extracting("field").isEqualTo("name");
        }
    }

    @Test
    void 氏名は100文字まで() {
        assertThat(new CustomerName("あ".repeat(100)).value()).hasSize(100);
        assertThatThrownBy(() -> new CustomerName("あ".repeat(101))).isInstanceOf(DomainViolation.class);
    }

    @Test
    void 連絡先は任意で_空白だけならなしとして扱い_200文字まで() {
        CustomerName name = new CustomerName("花子");
        assertThat(Customer.register(1L, name, null).contact()).isNull();
        assertThat(Customer.register(1L, name, "  ").contact()).isNull();
        assertThat(Customer.register(1L, name, " 03-0000-0000 ").contact()).isEqualTo("03-0000-0000");
        assertThat(Customer.register(1L, name, "x".repeat(200)).contact()).hasSize(200);
        assertThatThrownBy(() -> Customer.register(1L, name, "x".repeat(201))).isInstanceOf(DomainViolation.class)
                .extracting("field").isEqualTo("contact");
    }

    @Test
    void 登録した得意先はアカウントIDを持ち_採番されたIDを付けられる() {
        Customer customer = Customer.register(7L, new CustomerName("花子"), null);
        assertThat(customer.id()).isNull();
        assertThat(customer.accountId()).isEqualTo(7L);
        assertThat(customer.withId(new CustomerId(3L)).id()).isEqualTo(new CustomerId(3L));
    }
}
