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

  /** S3 だけの名前、アドレス、文。 */
  private static final Pattern PROJECTION_SCREEN =
      Pattern.compile(
          "projection|material|problems|days|推移|見込|内訳|絞り込|不足|廃棄|花材|種類を示|表示を変え",
          Pattern.CASE_INSENSITIVE);

  /** S7 だけの名前、アドレス、文。「電話番号」は C2 と S7 に共通の欄の名前なので除く。 */
  private static final Pattern PHONE_ORDER_SCREEN =
      Pattern.compile("phone-order|phoneOrder|電話(?!番号)", Pattern.CASE_INSENSITIVE);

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

  @Test
  @Tag("u6")
  @DisplayName("全画面で使うファイルに、S3 在庫推移の名前、アドレス、文がない（RD19）")
  void sharedScriptDoesNotKnowProjectionScreen() throws IOException {
    assertThat(linesWith(PROJECTION_SCREEN, Files.readString(ASSETS.resolve("app.js")))).isEmpty();
  }

  @ParameterizedTest
  @Tag("u6")
  @ValueSource(
      strings = {
        "fetch('/staff/projection?days=30');",
        "const material = button.value;",
        "status.textContent = '5 種類を示しています';",
        "notice.textContent = '表示を変えられませんでした';",
        "heading.textContent = 'バラ（赤）の内訳';",
        "const onlyProblems = true;",
        "label.textContent = '不足';",
        "label.textContent = '廃棄';"
      })
  @DisplayName("S3 の名前、アドレス、文を見つける")
  void findsProjectionScreenWords(String line) {
    assertThat(linesWith(PROJECTION_SCREEN, "'use strict';\n" + line)).containsExactly(line);
  }

  @Test
  @Tag("u8")
  @DisplayName("全画面で使うファイルに、S7 電話の注文の名前、アドレス、文がない（BR38.5）")
  void sharedScriptDoesNotKnowPhoneOrderScreen() throws IOException {
    assertThat(linesWith(PHONE_ORDER_SCREEN, Files.readString(ASSETS.resolve("app.js")))).isEmpty();
  }

  @ParameterizedTest
  @Tag("u8")
  @ValueSource(
      strings = {
        "fetch('/staff/phone-orders/new');",
        "const drop = url.searchParams.get('phoneOrder');",
        "notice.textContent = '電話の注文を受け付けました';",
        "mark.textContent = '電話';",
        "// 電話番号と電話の目印"
      })
  @DisplayName("S7 の名前、アドレス、文を見つける")
  void findsPhoneOrderScreenWords(String line) {
    assertThat(linesWith(PHONE_ORDER_SCREEN, "'use strict';\n" + line)).containsExactly(line);
  }

  @Test
  @Tag("u8")
  @DisplayName("C2 と S7 に共通の「電話番号」だけの行は、S7 の文とみなさない")
  void ignoresSharedPhoneNumberWord() {
    assertThat(linesWith(PHONE_ORDER_SCREEN, "'use strict';\n// 形の電話番号を確かめる")).isEmpty();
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
