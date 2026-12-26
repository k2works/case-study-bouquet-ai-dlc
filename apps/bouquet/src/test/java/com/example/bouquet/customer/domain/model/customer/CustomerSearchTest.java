package com.example.bouquet.customer.domain.model.customer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class CustomerSearchTest {

    private static Customer customer(String name, String contact) {
        return Customer.restore(new CustomerId(1L), 1L, new CustomerName(name), contact);
    }

    @Test
    void 検索語が空なら_すべての得意先に一致する() {
        assertThat(CustomerSearch.of(null).matches(customer("佐藤花子", null))).isTrue();
        assertThat(CustomerSearch.of("   ").matches(customer("佐藤花子", null))).isTrue();
        assertThat(CustomerSearch.of(null).isBlank()).isTrue();
    }

    @Test
    void ハイフンと空白だけの検索語も_空として扱う() {
        assertThat(CustomerSearch.of(" - 　－ ").isBlank()).isTrue();
    }

    @ParameterizedTest
    @CsvSource({
            "佐藤, true",          // 氏名の前方
            "花子, true",          // 氏名の後方
            "藤花, true",          // 氏名の途中
            "佐藤 花子, true",     // 空白を入れても一致する
            "佐藤　花子, true",    // 全角の空白
            "山本, false",
            "佐藤花子さん, false",  // 氏名より長い
    })
    void 氏名の部分一致(String keyword, boolean expected) {
        assertThat(CustomerSearch.of(keyword).matches(customer("佐藤花子", "090-1234-5678"))).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({
            "09012345678, true",       // ハイフンなしで一致する
            "090-1234-5678, true",
            "090-1234, true",
            "1234-56, true",           // 途中から
            "0901234 5678, true",      // 空白
            "090－1234, true",         // 全角のハイフン
            "090-9999, false",
            "03-0000-0000, false",
    })
    void 連絡先はハイフンと空白を除いて部分一致する(String keyword, boolean expected) {
        assertThat(CustomerSearch.of(keyword).matches(customer("佐藤花子", "090-1234-5678"))).isEqualTo(expected);
    }

    @Test
    void 連絡先がハイフンなしで登録されていても_ハイフン入りの検索語で一致する() {
        assertThat(CustomerSearch.of("090-1234").matches(customer("佐藤花子", "09012345678"))).isTrue();
    }

    @Test
    void 連絡先がなければ_連絡先では一致しない() {
        assertThat(CustomerSearch.of("090").matches(customer("佐藤花子", null))).isFalse();
    }

    @Test
    void 英字は大文字と小文字を区別しない() {
        assertThat(CustomerSearch.of("smith").matches(customer("John SMITH", null))).isTrue();
    }

    @Test
    void 検索語の前後の空白は取り除く() {
        assertThat(CustomerSearch.of("  佐藤 ").keyword()).isEqualTo("佐藤");
    }

    @Test
    void 比較用に整えた検索語は_ハイフンと空白を除いて小文字にする() {
        assertThat(CustomerSearch.of("090 - 1234").normalizedKeyword()).isEqualTo("0901234");
        assertThat(CustomerSearch.normalize("Ａb－ c")).isEqualTo("Ａbc".toLowerCase());
    }
}
