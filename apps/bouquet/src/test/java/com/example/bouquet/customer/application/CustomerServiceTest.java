package com.example.bouquet.customer.application;

import com.example.bouquet.account.application.AccountService;
import com.example.bouquet.customer.application.CustomerService.CustomerViolation;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 得意先の契約の結合テスト（H2）。アカウントの登録と同じトランザクションで確かめる。 */
@SpringBootTest
@Transactional
class CustomerServiceTest {

    private static final String PASSWORD = "correct-horse-1";

    @Autowired
    CustomerService service;
    @Autowired
    AccountService accounts;

    @Test
    void 登録すると得意先IDが発行され_アカウントとログインIDで結ばれる() {
        long customerId = service.register("花子", "hana", PASSWORD, "03-0000-0000");

        assertThat(service.findCustomerId("hana")).contains(customerId);
        assertThat(service.findInfo(customerId)).get().satisfies(info -> {
            assertThat(info.customerId()).isEqualTo(customerId);
            assertThat(info.name()).isEqualTo("花子");
        });
        assertThat(accounts.findAccountId("hana")).isPresent();
        assertThat(accounts.otpEnabled(accounts.findAccountId("hana").orElseThrow())).isFalse();
    }

    @Test
    void 氏名が空ならアカウントも作らない() {
        assertThatThrownBy(() -> service.register(" ", "hana", PASSWORD, null)).isInstanceOf(CustomerViolation.class)
                .extracting("field").isEqualTo("name");
        assertThat(accounts.findAccountId("hana")).isEmpty();
    }

    @Test
    void 同じログインIDでは登録できない() {
        service.register("花子", "hana", PASSWORD, null);
        assertThatThrownBy(() -> service.register("別の人", "hana", "correct-horse-2", null))
                .isInstanceOf(CustomerViolation.class).extracting("field").isEqualTo("loginId");
    }

    @Test
    void パスワードの方針に反すれば登録できない() {
        assertThatThrownBy(() -> service.register("花子", "hana", "short-1", null))
                .isInstanceOf(CustomerViolation.class).extracting("field").isEqualTo("password");
    }

    @Test
    void 得意先でないログインIDからは得意先IDを引けない() {
        accounts.register("owner1", PASSWORD, com.example.bouquet.account.domain.model.account.Role.OWNER);
        assertThat(service.findCustomerId("owner1")).isEmpty();
        assertThat(service.findCustomerId("nobody")).isEmpty();
        assertThat(service.findInfo(9999L)).isEmpty();
    }
}
