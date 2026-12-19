package bouquet.shared;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

@Tag("u1")
@DisplayName("入力の形をそろえる（BR1.1）")
class InputNormalizerTest {

  @Test
  @DisplayName("文字は、全角を含む前後の空白だけを除く")
  void stripsText() {
    assertThat(InputNormalizer.text(" 　バラ 赤　 ")).isEqualTo("バラ 赤");
    assertThat(InputNormalizer.text("　 ")).isEmpty();
    assertThat(InputNormalizer.text(null)).isEmpty();
  }

  @Test
  @DisplayName("説明の改行は、1 文字の改行にそろえる")
  void unifiesLineBreaks() {
    assertThat(InputNormalizer.text("春の\r\n花束\r\n")).isEqualTo("春の\n花束");
  }

  @Test
  @DisplayName("コードは半角の大文字に、担当者 ID は半角の小文字に直す")
  void convertsCodes() {
    assertThat(InputNormalizer.code(" ｂａ－００１ ")).isEqualTo("BA-001");
    assertThat(InputNormalizer.staffId(" Ｓａｔｏ‐１ ")).isEqualTo("sato-1");
    assertThat(InputNormalizer.code("バラ")).isEqualTo("バラ");
  }

  @ParameterizedTest
  @CsvSource({"１００,100", "' 3 ',3", "－１,-1", "0,0", "007,7"})
  @DisplayName("数は半角に直して、整数として読む")
  void readsIntegers(String input, int expected) {
    assertThat(InputNormalizer.integer(input)).isEqualTo(expected);
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "　", "1.5", "三", "1e3", "99999999999", "--1", "1 0"})
  @DisplayName("整数でないものは、値なしとする")
  void rejectsOthers(String input) {
    assertThat(InputNormalizer.integer(input)).isNull();
  }
}
