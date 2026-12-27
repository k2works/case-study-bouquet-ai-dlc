package bouquet.privacy.calculation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u8")
@DisplayName("求めの形と受注の件数の上限（BR46.2、BR46.5）")
class ErasureRulesTest {
  private static final String CUSTOMER = "b71c0000000000000000000000000001";

  @Test
  @DisplayName("上限は 1 か所の定数（仮の 1,000 件）。上限ちょうどは受け付け、1 件多いと断る")
  void limitIsOneConstant() {
    assertThat(ErasureLimits.MAX_ORDERS).isEqualTo(1_000);
    assertThat(ErasureRules.check(CUSTOMER, ErasureLimits.MAX_ORDERS))
        .isEqualTo(ErasureRules.Check.ACCEPTED);
    assertThat(ErasureRules.check(CUSTOMER, ErasureLimits.MAX_ORDERS + 1))
        .isEqualTo(ErasureRules.Check.TOO_MANY_ORDERS);
    assertThat(ErasureRules.check(CUSTOMER, 0)).isEqualTo(ErasureRules.Check.ACCEPTED);
  }

  @Test
  @DisplayName("得意先の番号は、32 桁の 16 進数だけ。空、null、大文字、長さ違い、記号を断る")
  void customerIdShape() {
    for (var bad :
        new String[] {
          null,
          "",
          "ABCD0000000000000000000000000001",
          "b71c",
          "../etc/passwd",
          CUSTOMER + "0",
          "b71c000000000000000000000000000g"
        }) {
      assertThat(ErasureRules.check(bad, 1)).as("%s", bad).isEqualTo(ErasureRules.Check.MALFORMED);
    }
  }

  @Test
  @DisplayName("求めの番号も同じ形。負の件数は受け付けない")
  void requestIdAndNegativeCount() {
    assertThat(ErasureRules.isRequestId("3f9a0000000000000000000000000001")).isTrue();
    assertThat(ErasureRules.isRequestId("3F9A0000000000000000000000000001")).isFalse();
    assertThat(ErasureRules.isRequestId(null)).isFalse();
    assertThat(ErasureRules.check(CUSTOMER, -1)).isEqualTo(ErasureRules.Check.MALFORMED);
  }
}
