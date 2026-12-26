package com.example.bouquet.customer.adapter.persistence;

import com.example.bouquet.customer.domain.model.customer.Customer;
import com.example.bouquet.customer.domain.model.customer.CustomerName;
import com.example.bouquet.customer.domain.model.customer.CustomerRepository;
import com.example.bouquet.customer.domain.model.customer.CustomerSearch;
import com.example.bouquet.customer.domain.model.customer.Destination;
import com.example.bouquet.customer.domain.model.customer.SavedDestination;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.EmptyResultDataAccessException;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 得意先リポジトリの結合テスト（H2・実 PostgreSQL で共有）。検索は、ドメインの一致の定義
 * （{@link CustomerSearch#matches}）との一致で確かめる（SQL とドメインの 2 か所に定義があるため。Bolt 5 のレビュー）。
 */
abstract class CustomerRepositoryScenarios {

    private static final LocalDateTime T1 = LocalDateTime.of(2026, 6, 1, 10, 0);

    @Autowired
    CustomerRepository customers;

    private Customer saved(Long accountId, String name, String contact) {
        Customer customer = accountId == null
                ? Customer.registerWithoutAccount(new CustomerName(name), contact)
                : Customer.register(accountId, new CustomerName(name), contact);
        return customers.save(customer);
    }

    @Test
    void ログインのない得意先を保存できる() {
        Customer saved = saved(null, "佐藤花子", "090-1234-5678");

        assertThat(saved.id()).isNotNull();
        assertThat(customers.findById(saved.id())).get().satisfies(c -> {
            assertThat(c.hasAccount()).isFalse();
            assertThat(c.name().value()).isEqualTo("佐藤花子");
            assertThat(c.contact()).isEqualTo("090-1234-5678");
        });
    }

    @Test
    void 複数のログインのない得意先を保存できる_アカウントIDのUNIQUEはnullを許す() {
        saved(null, "佐藤花子", "090-1234-5678");
        saved(null, "鈴木一郎", "080-1111-2222");

        assertThat(customers.search(CustomerSearch.of(""))).hasSizeGreaterThanOrEqualTo(2);
    }

    @Test
    void 氏名と連絡先を更新できる_アカウントは変わらない() {
        Customer saved = saved(null, "佐藤花子", "090-1234-5678");

        customers.update(saved.update(new CustomerName("佐藤はな"), "090-9999-0000"));

        assertThat(customers.findById(saved.id())).get().satisfies(c -> {
            assertThat(c.name().value()).isEqualTo("佐藤はな");
            assertThat(c.contact()).isEqualTo("090-9999-0000");
        });
    }

    @Test
    void 存在しない得意先の更新は_更新件数が0なので例外になる() {
        Customer ghost = saved(null, "佐藤花子", "090-1234-5678")
                .withId(new com.example.bouquet.customer.domain.model.customer.CustomerId(9_999_999L));

        assertThatThrownBy(() -> customers.update(ghost)).isInstanceOf(EmptyResultDataAccessException.class);
    }

    @Test
    void 検索の結果は_ドメインの一致の定義と同じである() {
        List<Customer> all = List.of(
                saved(null, "佐藤花子", "090-1234-5678"),
                saved(null, "佐藤 太郎", "09012345678"),
                saved(null, "鈴木一郎", "080-1111-2222"),
                saved(null, "John SMITH", "03-0000-0000"),
                saved(null, "高橋 100%_花", "070-0000-0000"),
                saved(null, "円\\記号", "070-0000-0001"),   // バックスラッシュ（LIKE のエスケープ文字）を含む氏名
                saved(null, "田中", "０９０－１２３４－０００１"));   // 全角の数字は、そのまま比べる（無視するのは空白と、ハイフン（- と －）だけ）

        for (String keyword : List.of("佐藤", "花子", "佐藤花子", "佐藤 花子", "09012345678", "090-1234", "1234-56",
                "1111", "smith", "SMITH", "john", "100%", "%", "_", "\\", "円\\", "100%_花", "０９０", "－", "-", "  ", "",
                "山本", "鈴木 一郎", "080 1111", "田中")) {
            CustomerSearch search = CustomerSearch.of(keyword);
            List<Long> expected = all.stream().filter(search::matches).map(c -> c.id().value()).sorted().toList();
            List<Long> actual = customers.search(search).stream().map(c -> c.id().value())
                    .filter(id -> all.stream().anyMatch(a -> a.id().value() == id)).sorted().toList();
            assertThat(actual).as("検索語「%s」", keyword).isEqualTo(expected);
        }
    }

    @Test
    void 検索の結果は_氏名の順で_上限の件数までである() {
        saved(null, "ほ得意先", "090-0000-0001");
        saved(null, "あ得意先", "090-0000-0002");

        List<Customer> found = customers.search(CustomerSearch.of("得意先"));

        assertThat(found).extracting(c -> c.name().value()).containsSubsequence("あ得意先", "ほ得意先");
        assertThat(found.size()).isLessThanOrEqualTo(CustomerSearch.LIMIT);
    }

    @Test
    void 届け先は_同じ内容なら1件にまとまり_最近使った順に返る() {
        Customer a = saved(null, "佐藤花子", "090-1234-5678");
        Destination yamada = new Destination("山田花子", "東京都千代田区 1-1", "03-0000-0000");
        Destination suzuki = new Destination("鈴木太郎", "大阪府大阪市 2-2", "06-0000-0000");

        customers.rememberDestination(a.id(), yamada, T1);
        customers.rememberDestination(a.id(), suzuki, T1.plusHours(1));
        assertThat(customers.destinationsOf(a.id())).extracting(SavedDestination::destination)
                .containsExactly(suzuki, yamada);

        // 同じ内容を使い直すと、増えず、最近使った順の先頭に来る（冪等）
        customers.rememberDestination(a.id(), yamada, T1.plusHours(2));

        List<SavedDestination> list = customers.destinationsOf(a.id());
        assertThat(list).extracting(SavedDestination::destination).containsExactly(yamada, suzuki);
    }

    @Test
    void 届け先は_得意先ごとに別々に持つ() {
        Customer a = saved(null, "佐藤花子", "090-1234-5678");
        Customer b = saved(null, "鈴木一郎", "080-1111-2222");
        Destination yamada = new Destination("山田花子", "東京都千代田区 1-1", "03-0000-0000");

        customers.rememberDestination(a.id(), yamada, T1);
        customers.rememberDestination(b.id(), yamada, T1);

        assertThat(customers.destinationsOf(a.id())).hasSize(1);
        assertThat(customers.destinationsOf(b.id())).hasSize(1);
    }

    @Test
    void 届け先の削除は_他の得意先の届け先を消さない() {
        Customer a = saved(null, "佐藤花子", "090-1234-5678");
        Customer b = saved(null, "鈴木一郎", "080-1111-2222");
        Destination yamada = new Destination("山田花子", "東京都千代田区 1-1", "03-0000-0000");
        customers.rememberDestination(a.id(), yamada, T1);
        long id = customers.destinationsOf(a.id()).get(0).id();

        assertThat(customers.deleteDestination(b.id(), id)).isFalse();   // 他人の届け先は消せない
        assertThat(customers.findDestination(b.id(), id)).isEmpty();      // 読めない
        assertThat(customers.findDestination(a.id(), id)).isPresent();
        assertThat(customers.deleteDestination(a.id(), id)).isTrue();
        assertThat(customers.destinationsOf(a.id())).isEmpty();
        assertThat(customers.deleteDestination(a.id(), id)).isFalse();   // もうない
    }
}
