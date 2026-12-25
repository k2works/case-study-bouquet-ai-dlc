package com.example.bouquet.ordering.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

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

  @ParameterizedTest
  @Tag("u5")
  @CsvSource({
    "A-0012, 12",
    "A-0001, 1",
    "A-9999, 9999",
    "A-10000, 10000",
    "A-999999999, 999999999"
  })
  @DisplayName("「A-」と 4 桁から 9 桁の数字の番号は受け付け、文字に戻すと同じになる（SD30、BR31.4）")
  void parsesNumber(String text, int value) {
    assertThat(OrderNumber.parse(text)).contains(new OrderNumber(value));
    assertThat(OrderNumber.parse(text).orElseThrow().text()).isEqualTo(text);
  }

  @ParameterizedTest
  @Tag("u5")
  @ValueSource(
      strings = {
        "A-012",
        "A-00012",
        "a-0012",
        "A-0012 ",
        " A-0012",
        "",
        "A-",
        "A-1234567890",
        "A-99999999999999999999",
        "A--001",
        "A-+0012",
        "A-００１２",
        "B-0012",
        "A-0012' OR '1'='1",
        "<script>alert(1)</script>"
      })
  @DisplayName("形の合わない値は受け付けない。0 で埋めすぎた番号、小文字、空白、10 桁、全角、SQL とスクリプトの形の文字（SD30）")
  void refusesOtherShapes(String text) {
    assertThat(OrderNumber.parse(text)).isEmpty();
  }

  @ParameterizedTest
  @Tag("u5")
  @MethodSource("longTexts")
  @DisplayName("1,000 文字の値と、届かなかった値は受け付けない")
  void refusesLongOrMissing(String text) {
    assertThat(OrderNumber.parse(text)).isEmpty();
  }

  @Test
  @Tag("u5")
  @DisplayName("今の読み方（保存先から読んだ値）は変わらない")
  void keepsStoredReading() {
    assertThat(OrderNumber.of("A-0012")).isEqualTo(new OrderNumber(12));
  }

  static Stream<String> longTexts() {
    return Stream.of("A-" + "1".repeat(998), "1".repeat(1_000), null);
  }
}
