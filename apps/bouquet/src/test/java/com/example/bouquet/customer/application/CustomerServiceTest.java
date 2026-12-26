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

    private static final java.time.LocalDateTime USED = java.time.LocalDateTime.of(2026, 6, 1, 10, 0);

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

    // ---- Bolt 6: 電話の客・検索・修正・届け先 ----

    @Test
    void 電話の客を登録すると_ログインのない得意先として検索できる() {
        long id = service.registerPhoneCustomer("佐藤花子", "090-1234-5678");

        assertThat(service.search("09012345678")).extracting(CustomerService.CustomerSummary::customerId).contains(id);
        assertThat(service.findInfo(id)).get().extracting(CustomerService.CustomerInfo::name).isEqualTo("佐藤花子");
        assertThat(service.detail(id)).get().satisfies(d -> {
            assertThat(d.summary().hasAccount()).isFalse();
            assertThat(d.summary().contact()).isEqualTo("090-1234-5678");
            assertThat(d.destinations()).isEmpty();
        });
    }

    @Test
    void 同じ連絡先の得意先を探せる_ハイフンと空白の違いは同じとみなし_部分一致は同じとみなさない() {
        // 共有の DB に、ほかのテストの得意先が残っていても影響されないよう、このテストだけの連絡先を使う
        String unique = String.format("%08d", System.nanoTime() % 100_000_000L);
        String contact = "070-" + unique.substring(0, 4) + "-" + unique.substring(4);
        long id = service.registerPhoneCustomer("佐藤花子", contact);
        service.registerPhoneCustomer("鈴木一郎", contact + "9");   // 連絡先が長いだけの別の客

        assertThat(service.findSameContact("070 " + unique.substring(0, 4) + " " + unique.substring(4)))
                .extracting(CustomerService.CustomerSummary::customerId).containsExactly(id);
        assertThat(service.findSameContact("070" + unique)).extracting(CustomerService.CustomerSummary::customerId)
                .containsExactly(id);
        assertThat(service.findSameContact("090-0000-0000")).isEmpty();
        assertThat(service.findSameContact(" ")).isEmpty();
        assertThat(service.findSameContact(null)).isEmpty();
    }

    @Test
    void 電話の客は_連絡先と氏名が必須() {
        assertThatThrownBy(() -> service.registerPhoneCustomer("佐藤花子", " ")).isInstanceOf(CustomerViolation.class)
                .extracting("field").isEqualTo("contact");
        assertThatThrownBy(() -> service.registerPhoneCustomer("", "090-1234-5678")).isInstanceOf(CustomerViolation.class)
                .extracting("field").isEqualTo("name");
    }

    @Test
    void ログインのある得意先は_ログインありとして検索結果に出る() {
        long id = service.register("花子", "hana-search", PASSWORD, "03-0000-0000");

        assertThat(service.search("03-0000")).filteredOn(c -> c.customerId() == id).singleElement()
                .satisfies(c -> assertThat(c.hasAccount()).isTrue());
    }

    @Test
    void 一致する得意先がなければ_検索結果は空() {
        assertThat(service.search("一致しない検索語_該当なし")).isEmpty();
    }

    @Test
    void 得意先を修正できる_氏名がなければ修正されない() {
        long id = service.registerPhoneCustomer("佐藤花子", "090-1234-5678");

        service.update(id, "佐藤はな", "090-9999-0000");
        assertThat(service.detail(id)).get().satisfies(d -> {
            assertThat(d.summary().name()).isEqualTo("佐藤はな");
            assertThat(d.summary().contact()).isEqualTo("090-9999-0000");
        });

        assertThatThrownBy(() -> service.update(id, " ", "090-0000-0000")).isInstanceOf(CustomerViolation.class)
                .extracting("field").isEqualTo("name");
        assertThat(service.detail(id)).get().extracting(d -> d.summary().name()).isEqualTo("佐藤はな");
    }

    @Test
    void 存在しない得意先は修正できない() {
        assertThatThrownBy(() -> service.update(9_999_999L, "誰か", "090-0000-0000"))
                .isInstanceOf(CustomerViolation.class).extracting("field").isEqualTo("customerId");
    }

    @Test
    void 届け先を保存すると_一覧に出る_同じ内容は1件にまとまる() {
        long id = service.registerPhoneCustomer("佐藤花子", "090-1234-5678");

        service.rememberDestination(id, "山田花子", "東京都千代田区 1-1", "03-0000-0000", USED);
        service.rememberDestination(id, "鈴木太郎", "大阪府大阪市 2-2", "06-0000-0000", USED.plusHours(1));
        service.rememberDestination(id, "山田花子", "東京都千代田区 1-1", "03-0000-0000", USED.plusHours(2));

        assertThat(service.destinations(id)).extracting(CustomerService.DestinationView::name)
                .containsExactly("山田花子", "鈴木太郎");
    }

    @Test
    void 届け先の保存は_内容の誤りと存在しない得意先を拒む() {
        long id = service.registerPhoneCustomer("佐藤花子", "090-1234-5678");

        assertThatThrownBy(() -> service.rememberDestination(id, "", "住所", "電話", USED)).isInstanceOf(CustomerViolation.class)
                .extracting("field").isEqualTo("destinationName");
        assertThatThrownBy(() -> service.rememberDestination(9_999_999L, "山田花子", "住所", "電話", USED))
                .isInstanceOf(CustomerViolation.class).extracting("field").isEqualTo("customerId");
    }

    @Test
    void 届け先を削除できる_他の得意先の届け先は読めず消せない() {
        long a = service.registerPhoneCustomer("佐藤花子", "090-1234-5678");
        long b = service.registerPhoneCustomer("鈴木一郎", "080-1111-2222");
        service.rememberDestination(a, "山田花子", "東京都千代田区 1-1", "03-0000-0000", USED);
        long destinationId = service.destinations(a).get(0).destinationId();

        assertThat(service.findDestination(b, destinationId)).isEmpty();
        assertThat(service.deleteDestination(b, destinationId)).isFalse();
        assertThat(service.findDestination(a, destinationId)).isPresent();
        assertThat(service.deleteDestination(a, destinationId)).isTrue();
        assertThat(service.destinations(a)).isEmpty();
    }
}
