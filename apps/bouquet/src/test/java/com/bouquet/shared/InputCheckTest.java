package com.bouquet.shared;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/** 入力の検査を確かめます（BR1.1、NFR5.6）。 */
@Tag("u1")
class InputCheckTest {

  private final InputCheck check = new InputCheck();

  @Test
  void 文章は前後の空白を除き_見た目の文字数で上限まで受け取る() {
    String flowers = "💐".repeat(100);

    assertThat(check.text("name", " \u3000赤バラ\u00a0", 100)).isEqualTo("赤バラ");
    assertThat(check.text("name", " " + flowers + " ", 100)).isEqualTo(flowers);
    assertThat(check.errors()).isEmpty();
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(strings = {"", " ", "\u3000", "\u00a0"})
  void 必須の文章が空なら断る(String value) {
    check.text("name", value, 100);

    assertThat(check.errors()).containsExactly(new FieldError("name", FieldReason.EMPTY));
  }

  @Test
  void 上限を_1_文字超えたら_今の長さを付けて断る() {
    check.text("name", "花".repeat(101), 100);

    assertThat(check.errors())
        .containsExactly(new FieldError("name", null, FieldReason.TOO_LONG, "101"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"赤\u0000バラ", "赤\nバラ", "赤\u0007バラ", "赤\ud800バラ"})
  void 保存すると壊れる文字を断る(String value) {
    check.text("name", value, 100);

    assertThat(check.errors()).containsExactly(new FieldError("name", FieldReason.FORMAT));
  }

  @Test
  void 省ける長い文章は_改行をそろえて受け取り_空ならなしにする() {
    assertThat(check.optionalLongText("message", "お誕生日\r\nおめでとう\r\n", 1000))
        .isEqualTo("お誕生日\nおめでとう");
    assertThat(check.optionalLongText("message", " \r\n ", 1000)).isNull();
    assertThat(check.optionalLongText("message", null, 1000)).isNull();
    assertThat(check.errors()).isEmpty();
  }

  @ParameterizedTest
  @CsvSource({
    "1, 1",
    "9999, 9999",
    "' 10 ', 10",
    "0010, 10",
  })
  void 整数は範囲の両端まで受け取る(String value, int expected) {
    assertThat(check.integer("quantity", value, 1, 9999)).isEqualTo(expected);
    assertThat(check.errors()).isEmpty();
  }

  @ParameterizedTest
  @CsvSource({
    "'', EMPTY",
    "abc, FORMAT",
    "1.5, FORMAT",
    "１０, FORMAT",
    "+1, FORMAT",
    "0, OUT_OF_RANGE",
    "-1, OUT_OF_RANGE",
    "-99999999999999999999, OUT_OF_RANGE"
  })
  void 整数でない値と_範囲の外の値を断る(String value, FieldReason expected) {
    check.integer("quantity", value, 1, 9999);

    assertThat(check.errors()).containsExactly(new FieldError("quantity", expected));
  }

  @ParameterizedTest
  @Tag("u3")
  @ValueSource(strings = {"10000", "99999999999999999999"})
  void 上限を超えた整数は_上限の値を付けて断る(String value) {
    check.integer("quantity", value, 1, 9999);

    assertThat(check.errors())
        .containsExactly(new FieldError("quantity", null, FieldReason.OUT_OF_RANGE, "9999"));
  }

  @Test
  void 日付は西暦_4_桁の形だけを受け取る() {
    assertThat(check.date("deliveryDate", "2026-12-25")).isEqualTo(LocalDate.of(2026, 12, 25));
    assertThat(check.errors()).isEmpty();
  }

  @ParameterizedTest
  @CsvSource({
    "'', EMPTY",
    "2026/12/25, FORMAT",
    "2026-2-3, FORMAT",
    "2026-02-30, FORMAT",
    "12026-01-01, FORMAT",
    "0000-01-01, FORMAT",
    "+2026-01-01, FORMAT"
  })
  void 日付でない値を断る(String value, FieldReason expected) {
    check.date("deliveryDate", value);

    assertThat(check.errors()).containsExactly(new FieldError("deliveryDate", expected));
  }

  @Test
  void 見つかった誤りを_行の番号を付けて_すべて集める() {
    check.text("name", "", 100);
    check.inRow(1).integer("quantity", "0", 1, 9999);

    assertThat(check.errors())
        .containsExactly(
            new FieldError("name", FieldReason.EMPTY),
            new FieldError("quantity", 1, FieldReason.OUT_OF_RANGE, null));
    assertThat(check.<String>resultOf(() -> "使わない").refusedFor(RefusalReason.INVALID_INPUT))
        .isTrue();
  }
}
