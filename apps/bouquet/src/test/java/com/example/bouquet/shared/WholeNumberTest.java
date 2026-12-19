package com.example.bouquet.shared;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

@Tag("u1")
@DisplayName("0 以上の整数の読み取り")
class WholeNumberTest {

  @ParameterizedTest
  @CsvSource({"0,0", "5,5", "007,7", "2147483647,2147483647"})
  @DisplayName("0 以上の整数を読む")
  void readsWholeNumber(String text, int expected) {
    assertThat(WholeNumber.parse(text)).hasValue(expected);
  }

  @ParameterizedTest
  @ValueSource(strings = {"", " ", "-1", "+1", "1.5", "1,000", "５", "abc", "1e3", "2147483648"})
  @DisplayName("ほかの文字や、大きすぎる数は読まない")
  void refusesOtherText(String text) {
    assertThat(WholeNumber.parse(text)).isEmpty();
  }
}
