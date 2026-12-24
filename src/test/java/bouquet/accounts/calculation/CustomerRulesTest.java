package bouquet.accounts.calculation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u5")
@DisplayName("得意先の入力の確かめ（BR29.1、BR29.2、NFR13.7）")
class CustomerRulesTest {

  @Test
  @DisplayName("氏名は 1 から 50 文字。0 文字と 51 文字は使えない。サロゲートペアは 1 文字")
  void checksNameBoundaries() {
    assertThat(CustomerRules.isValidName("")).isFalse();
    assertThat(CustomerRules.isValidName("あ")).isTrue();
    assertThat(CustomerRules.isValidName("あ".repeat(50))).isTrue();
    assertThat(CustomerRules.isValidName("あ".repeat(51))).isFalse();
    assertThat(CustomerRules.isValidName("𠮷".repeat(50))).isTrue();
    assertThat(CustomerRules.isValidName("𠮷".repeat(51))).isFalse();
  }

  @Test
  @DisplayName("氏名に改行と制御の文字は使えない")
  void rejectsControlInName() {
    assertThat(CustomerRules.isValidName("山田\n太郎")).isFalse();
    assertThat(CustomerRules.isValidName("山田\u0000")).isFalse();
  }

  @Test
  @DisplayName("メールアドレスは、前後の空白を除き、全角を半角にし、小文字にそろえる")
  void normalizesEmail() {
    assertThat(CustomerRules.normalizeEmail("  Hanako@Example.COM "))
        .isEqualTo("hanako@example.com");
    assertThat(CustomerRules.normalizeEmail("ａ＠ｅｘａｍｐｌｅ．ｃｏｍ")).isEqualTo("a@example.com");
  }

  @Test
  @DisplayName("メールアドレスの形の確かめ")
  void checksEmailShape() {
    assertThat(CustomerRules.isValidEmail("a@b.co")).isTrue();
    assertThat(CustomerRules.isValidEmail("a.b+c@sub.example.com")).isTrue();
    for (var bad :
        new String[] {
          "", "a", "a@", "@b.co", "a@b", "a@@b.co", "a b@c.co", "a@b..co", "a@.co", "a@b.\n"
        }) {
      assertThat(CustomerRules.isValidEmail(bad)).as(bad).isFalse();
    }
  }

  @Test
  @DisplayName("メールアドレスは 254 文字まで。255 文字は使えない")
  void checksEmailLength() {
    var domain = "@example.com";
    var ok = "a".repeat(254 - domain.length()) + domain;
    assertThat(ok).hasSize(254);
    assertThat(CustomerRules.isValidEmail(ok)).isTrue();
    assertThat(CustomerRules.isValidEmail("a" + ok)).isFalse();
  }

  @Test
  @DisplayName("パスワードは 12 から 64 文字。11 文字と 65 文字は使えない")
  void checksPasswordBoundaries() {
    assertThat(CustomerRules.isValidPasswordLength("a".repeat(11))).isFalse();
    assertThat(CustomerRules.isValidPasswordLength("a".repeat(12))).isTrue();
    assertThat(CustomerRules.isValidPasswordLength("a".repeat(64))).isTrue();
    assertThat(CustomerRules.isValidPasswordLength("a".repeat(65))).isFalse();
    assertThat(CustomerRules.isValidPasswordLength("𠮷".repeat(12))).isTrue();
  }
}
