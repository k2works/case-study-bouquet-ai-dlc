package com.bouquet.ordering.screen;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/** 注文番号の見せ方と、アドレスからの読み取りを確かめます（BR4.7）。 */
@Tag("u1")
class OrderNumberTest {

  @ParameterizedTest
  @CsvSource({"1, 00001", "12345, 12345", "123456, 123456"})
  void 五桁になるまで前に_0_を付け_見せた形からも元の番号に戻せる(long value, String display) {
    assertThat(new OrderNumber(value).display()).isEqualTo(display);
    assertThat(OrderNumber.parse(display)).contains(new OrderNumber(value));
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(strings = {"", "abc", "-1", "0", "00000", "１２３", "1.5", "99999999999999999999"})
  void 番号でないものは読み取らない(String value) {
    assertThat(OrderNumber.parse(value)).isEmpty();
  }
}
