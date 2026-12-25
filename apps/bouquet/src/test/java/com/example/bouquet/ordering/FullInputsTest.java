package com.example.bouquet.ordering;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u4")
@DisplayName("上限いっぱいの入力は、見た目の文字数も符号の数も上限ちょうど")
class FullInputsTest {

  private static final Pattern GRAPHEME = Pattern.compile("\\X");

  @Test
  @DisplayName("名前は 50 文字と符号 200")
  void fillsName() {
    assertThat(shown(FullInputs.NAME)).isEqualTo(50);
    assertThat(codePoints(FullInputs.NAME)).isEqualTo(200);
  }

  @Test
  @DisplayName("住所とメッセージは、改行を 2 つ含む 200 文字と符号 800")
  void fillsLines() {
    assertThat(shown(FullInputs.LINES)).isEqualTo(200);
    assertThat(codePoints(FullInputs.LINES)).isEqualTo(800);
    assertThat(FullInputs.LINES.chars().filter(c -> c == '\n').count()).isEqualTo(2);
  }

  @Test
  @DisplayName("メールアドレスは 254 文字と符号 1,016、電話番号は数字 11 個とハイフン 9 個")
  void fillsEmailAndPhone() {
    assertThat(shown(FullInputs.EMAIL)).isEqualTo(254);
    assertThat(codePoints(FullInputs.EMAIL)).isEqualTo(1_016);
    assertThat(FullInputs.PHONE).hasSize(20);
    assertThat(FullInputs.PHONE.chars().filter(Character::isDigit).count()).isEqualTo(11);
  }

  private static long shown(String text) {
    return GRAPHEME.matcher(text).results().count();
  }

  private static int codePoints(String text) {
    return text.codePointCount(0, text.length());
  }
}
