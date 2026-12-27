package bouquet.staffweb;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u8")
@DisplayName("個人情報を消す画面の言葉（NFR15.10）")
class PrivacyMessagesTest {
  /** 手元の命令の名前は、そのまま書く。 */
  private static final Set<String> ALLOWED = Set.of("status");

  private static final Pattern ENGLISH = Pattern.compile("[A-Za-z]{2,}");

  private static List<String> texts() throws IllegalAccessException {
    var found = new ArrayList<String>();
    for (var field : PrivacyMessages.class.getDeclaredFields()) {
      if (Modifier.isStatic(field.getModifiers()) && field.getType() == String.class) {
        field.setAccessible(true);
        found.add((String) field.get(null));
      }
    }
    found.add(PrivacyMessages.tooManyOrders());
    return found;
  }

  @Test
  @DisplayName("すべての言葉は日本語で、英語の混入がない（手元の命令の名前を除く）")
  void hasNoEnglishWords() throws IllegalAccessException {
    var texts = texts();
    assertThat(texts).hasSizeGreaterThan(20);
    for (var text : texts) {
      var matcher = ENGLISH.matcher(text);
      while (matcher.find()) {
        assertThat(ALLOWED)
            .as("英語の混入: %s（%s）".formatted(matcher.group(), text))
            .contains(matcher.group());
      }
    }
  }

  @Test
  @DisplayName("消去済みの印は 1 か所の言葉で、結果の言葉は個人情報を含まない")
  void hasOneErasedText() {
    assertThat(PrivacyMessages.ERASED).isEqualTo("個人情報は消去済みです");
    assertThat(PrivacyMessages.COMPLETED).doesNotContain("様");
  }
}
