package com.example.bouquet.customer.domain.model.customer;

import com.example.bouquet.customer.domain.model.DomainViolation;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DestinationTest {

    @Test
    void 前後の空白は取り除かれる() {
        Destination d = new Destination(" 山田花子 ", " 東京都千代田区 1-1 ", " 03-0000-0000 ");

        assertThat(d).isEqualTo(new Destination("山田花子", "東京都千代田区 1-1", "03-0000-0000"));
    }

    @Test
    void 氏名_住所_電話番号は必須() {
        assertThatThrownBy(() -> new Destination("", "住所", "電話")).isInstanceOf(DomainViolation.class)
                .extracting("field").isEqualTo("destinationName");
        assertThatThrownBy(() -> new Destination("氏名", " ", "電話")).isInstanceOf(DomainViolation.class)
                .extracting("field").isEqualTo("destinationAddress");
        assertThatThrownBy(() -> new Destination("氏名", "住所", null)).isInstanceOf(DomainViolation.class)
                .extracting("field").isEqualTo("destinationPhone");
    }

    @Test
    void 長さの上限は_氏名100_住所300_電話番号30() {
        assertThat(new Destination("あ".repeat(100), "あ".repeat(300), "1".repeat(30))).isNotNull();
        assertThatThrownBy(() -> new Destination("あ".repeat(101), "住所", "電話")).isInstanceOf(DomainViolation.class);
        assertThatThrownBy(() -> new Destination("氏名", "あ".repeat(301), "電話")).isInstanceOf(DomainViolation.class);
        assertThatThrownBy(() -> new Destination("氏名", "住所", "1".repeat(31))).isInstanceOf(DomainViolation.class);
    }

    @Test
    void 文字列表現に個人情報を出さない() {
        assertThat(new Destination("山田花子", "東京都千代田区 1-1", "03-0000-0000").toString())
                .doesNotContain("山田").doesNotContain("東京").doesNotContain("03-0000");
    }
}
