package bouquet.stockplanning.calculation;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u3")
@DisplayName("廃棄率の計算（BR16.1、BR16.2）")
class DisposalRatesTest {

  @Test
  @DisplayName("廃棄本数を入荷本数で割った百分率を、小数 1 桁で返す")
  void dividesWithOneDecimal() {
    assertThat(DisposalRates.rate(100, 10)).isEqualByComparingTo(new BigDecimal("10.0"));
    assertThat(DisposalRates.rate(3, 1)).isEqualByComparingTo(new BigDecimal("33.3"));
    assertThat(DisposalRates.rate(3, 2)).isEqualByComparingTo(new BigDecimal("66.7"));
    assertThat(DisposalRates.rate(100, 10).scale()).isEqualTo(1);
  }

  @Test
  @DisplayName("小数 2 桁目が 5 なら切り上げる")
  void roundsHalfUp() {
    assertThat(DisposalRates.rate(1000, 1)).isEqualByComparingTo(new BigDecimal("0.1"));
    assertThat(DisposalRates.rate(800, 1)).isEqualByComparingTo(new BigDecimal("0.1"));
    assertThat(DisposalRates.rate(8000, 5)).isEqualByComparingTo(new BigDecimal("0.1"));
    assertThat(DisposalRates.rate(8000, 1)).isEqualByComparingTo(new BigDecimal("0.0"));
  }

  @Test
  @DisplayName("入荷が 0 本なら、率は空とする。廃棄が 0 本なら 0.0")
  void returnsNothingWithoutReceipts() {
    assertThat(DisposalRates.rate(0, 0)).isNull();
    assertThat(DisposalRates.rate(0, 5)).isNull();
    assertThat(DisposalRates.rate(50, 0)).isEqualByComparingTo(BigDecimal.ZERO);
  }

  @Test
  @DisplayName("期間より前に入荷した分の廃棄で、100% を超えてもそのまま返す")
  void allowsMoreThanHundred() {
    assertThat(DisposalRates.rate(10, 25)).isEqualByComparingTo(new BigDecimal("250.0"));
  }
}
