package com.example.bouquet.ordering.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.shared.InputText;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@Tag("u4")
@DisplayName("注文の文字の整え方")
class OrderTextTest {

  @ParameterizedTest
  @ValueSource(strings = {"\u3000", "\u00a0", "\u2028", "\u2029", "\u202f", "\u205f", "\u1680"})
  @DisplayName("前後の White_Space の文字（全角の空白、NBSP、行と段落の区切りなど）を除く（BR23.6）")
  void stripsWhiteSpaceAtEdges(String space) {
    assertThat(OrderText.normalize(space + "見本 花子" + space + space)).isEqualTo("見本 花子");
  }

  @Test
  @DisplayName("White_Space だけの文字は、空になる（BR23.6、U1 の BR3.1）")
  void turnsOnlySpacesIntoEmpty() {
    assertThat(OrderText.normalize("\u3000\u00a0 \t\u2028\r\n")).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(strings = {"\ufeff", "\u200b"})
  @DisplayName("U+FEFF と U+200B は White_Space でないので、前後でも除かない（BR23.6）")
  void keepsZeroWidthCharacters(String zeroWidth) {
    assertThat(OrderText.normalize(zeroWidth + "見本" + zeroWidth))
        .isEqualTo(zeroWidth + "見本" + zeroWidth);
  }

  @Test
  @DisplayName("あいだの空白は除かない")
  void keepsInnerSpaces() {
    assertThat(OrderText.normalize("\u00a0見本\u3000\u00a0花子\u00a0")).isEqualTo("見本\u3000\u00a0花子");
  }

  @Test
  @DisplayName("CRLF と CR だけの改行を、どちらも LF にそろえる（U1 のまま。BR23.4）")
  void unifiesLineBreaks() {
    assertThat(OrderText.normalize("1 行目\r\n2 行目\r3 行目\n4 行目")).isEqualTo("1 行目\n2 行目\n3 行目\n4 行目");
  }

  @Test
  @DisplayName("届かなかった値は、空の文字として扱う")
  void treatsMissingAsEmpty() {
    assertThat(OrderText.normalize(null)).isEmpty();
  }

  @Test
  @DisplayName("shared の InputText の整え方は変えない（U1 から U3 のまま）")
  void leavesSharedInputTextAsItWas() {
    assertThat(InputText.strip("\u3000見本\u3000")).isEqualTo("見本");
    assertThat(InputText.strip("\u00a0見本\u00a0")).isEqualTo("\u00a0見本\u00a0");
  }
}
