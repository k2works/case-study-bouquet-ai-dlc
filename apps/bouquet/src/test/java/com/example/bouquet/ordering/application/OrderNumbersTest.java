package com.example.bouquet.ordering.application;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** 画面の部品が、受注番号の形かを Ordering に尋ねる方法（SD46、LC24）。 */
@Tag("u8")
@DisplayName("受注番号の形")
class OrderNumbersTest {

  @ParameterizedTest
  @ValueSource(strings = {"A-0001", "A-0014", "A-9999", "A-10000", "A-999999999"})
  @DisplayName("「A-」と 4 桁から 9 桁の数字で、書き直すと同じになるものを受け付ける（SD46）")
  void acceptsOrderNumbers(String text) {
    assertThat(OrderNumbers.isWellFormed(text)).isTrue();
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(
      strings = {
        "A-001",
        "A-1000000000",
        "A-00014",
        "A-0000000014",
        "a-0014",
        "B-1",
        "A-００１４",
        " A-0014",
        "A-0014 ",
        "A-0014\n"
      })
  @DisplayName("桁の足りない、多すぎる、余分な 0 のある、小文字、ほかの文字、全角の数字、前後の空白、改行のある値と、空と null を断る（SD46）")
  void refusesOtherTexts(String text) {
    assertThat(OrderNumbers.isWellFormed(text)).isFalse();
  }
}
