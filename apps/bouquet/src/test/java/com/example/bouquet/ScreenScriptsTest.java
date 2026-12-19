package com.example.bouquet;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** 画面の動きのファイルの決まり（NFR12.6、SD10）。 */
@Tag("u2")
@DisplayName("画面の動きのファイル")
class ScreenScriptsTest {

  private static final Path ASSETS = Path.of("src/main/resources/assets");

  /** 文字をそのまま HTML や命令にする書き方。 */
  private static final Pattern RAW_HTML =
      Pattern.compile(
          "innerHTML|outerHTML|insertAdjacentHTML|setHTMLUnsafe|parseHTMLUnsafe|srcdoc"
              + "|createContextualFragment|document\\.write|\\beval\\(|new Function");

  /** S4 だけの名前、アドレス、文。 */
  private static final Pattern STOCK_SCREEN =
      Pattern.compile("stock|arriv|\\blots?\\b|在庫|入荷", Pattern.CASE_INSENSITIVE);

  @Test
  @DisplayName("文字をそのまま HTML にする書き方が、どのファイルにもない（SD10）")
  void hasNoRawHtml() throws IOException {
    List<Path> scripts;
    try (Stream<Path> files = Files.list(ASSETS)) {
      scripts = files.filter(file -> file.toString().endsWith(".js")).toList();
    }

    assertThat(scripts).hasSizeGreaterThanOrEqualTo(2);
    for (Path script : scripts) {
      assertThat(linesWith(RAW_HTML, Files.readString(script))).as(script.toString()).isEmpty();
    }
  }

  @Test
  @DisplayName("全画面で使うファイルに、S4 の名前、アドレス、文がない（NFR12.6）")
  void sharedScriptDoesNotKnowStockScreen() throws IOException {
    assertThat(linesWith(STOCK_SCREEN, Files.readString(ASSETS.resolve("app.js")))).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "row.innerHTML = text;",
        "row.insertAdjacentHTML('beforeend', text);",
        "document.write(text);",
        "eval(text);"
      })
  @DisplayName("文字をそのまま HTML にする書き方を見つける")
  void findsRawHtml(String line) {
    assertThat(linesWith(RAW_HTML, "'use strict';\n" + line)).containsExactly(line);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "fetch('/staff/stock');",
        "const arrivalRows = [];",
        "label.textContent = '入荷予定';",
        "label.textContent = '在庫';"
      })
  @DisplayName("S4 の名前、アドレス、文を見つける")
  void findsStockScreenWords(String line) {
    assertThat(linesWith(STOCK_SCREEN, "'use strict';\n" + line)).containsExactly(line);
  }

  private static List<String> linesWith(Pattern pattern, String script) {
    return script.lines().filter(line -> pattern.matcher(line).find()).toList();
  }
}
