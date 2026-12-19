package com.example.bouquet.ordering.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@Tag("u1")
@DisplayName("受注番号")
class OrderNumberTest {

  @ParameterizedTest
  @CsvSource({"0, A-0001", "41, A-0042", "9998, A-9999", "9999, A-10000", "10000, A-10001"})
  @DisplayName("A-0001 から 1 ずつ増え、9999 の次は A-10000 になる。その形から読み直せる（BR4.4）")
  void countsUp(int last, String expected) {
    OrderNumber next = new OrderNumber(last).next();

    assertThat(next.text()).isEqualTo(expected);
    assertThat(OrderNumber.of(expected)).isEqualTo(new OrderNumber(last + 1));
  }
}
