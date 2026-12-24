package com.bouquet;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * 書いてはいけないものが、画面の型と SQL にないことを確かめます（NFR5.7、NFR11.3）。
 *
 * <p>今の日時を直接求めるコードの禁止（NFR9.1）は、Checkstyle が確かめます。
 */
@Tag("u1")
class SourceRulesTest {

  private static final Path MAIN = Path.of("src/main");
  private static final List<String> SCHEMAS =
      List.of("accounts", "catalog", "ordering", "inventory");

  /** 入力された文字を、そのまま HTML として出す書き方です。 */
  private static final Pattern RAW_HTML = Pattern.compile("th:utext|\\[\\(");

  @Test
  void 画面の型に_文字をそのまま_HTML_として出す書き方がない() {
    assertThat(filesUnder(MAIN.resolve("resources/templates"), ".html"))
        .isNotEmpty()
        .allSatisfy(file -> assertThat(read(file)).doesNotContainPattern(RAW_HTML));
  }

  @ParameterizedTest
  @ValueSource(strings = {"accounts", "catalog", "ordering", "inventory"})
  void 部品は_ほかの部品のスキーマを読み書きしない(String module) {
    Pattern others = schemasOtherThan(module);
    assertThat(filesUnder(MAIN.resolve("java/com/bouquet/" + module), ".java"))
        .isNotEmpty()
        .allSatisfy(file -> assertThat(read(file)).doesNotContainPattern(others));
    assertThat(filesUnder(MAIN.resolve("resources/db/migration"), "__" + module + ".sql"))
        .isNotEmpty()
        .allSatisfy(file -> assertThat(read(file)).doesNotContainPattern(others));
  }

  @ParameterizedTest
  @ValueSource(strings = {"shared", "storefront", "staffconsole", "web", "projection", "tool"})
  void 表を持たないまとまりは_どのスキーマも読み書きしない(String module) {
    Pattern any = schemasOtherThan(module);
    assertThat(filesUnder(MAIN.resolve("java/com/bouquet/" + module), ".java"))
        .isNotEmpty()
        .allSatisfy(file -> assertThat(read(file)).doesNotContainPattern(any));
  }

  @Test
  void 検査は_違反を見つけられる() {
    Pattern others = schemasOtherThan("ordering");
    assertThat("select * from catalog.item").containsPattern(others);
    assertThat("join\n  accounts.customer c on").containsPattern(others);
    assertThat("@Table(schema = \"catalog\", name = \"item\")").containsPattern(others);
    assertThat("select * from ordering.customer_order").doesNotContainPattern(others);
    assertThat("import com.bouquet.catalog.screen.ItemRow;").doesNotContainPattern(others);
    assertThat("<p th:utext=\"${message}\">").containsPattern(RAW_HTML);
  }

  @Test
  @Tag("u5")
  void 在庫の表は_商品の表への外部キーも読み書きも持てない() {
    Pattern others = schemasOtherThan("inventory");

    assertThat("foreign key (item_id) references catalog.item").containsPattern(others);
    assertThat("select * from catalog.item").containsPattern(others);
    assertThat("select * from inventory.item_stock").doesNotContainPattern(others);
  }

  private static Pattern schemasOtherThan(String module) {
    String names = String.join("|", SCHEMAS.stream().filter(s -> !s.equals(module)).toList());
    return Pattern.compile(
        "(?i)\\b(from|join|into|update|references|table|truncate)\\s+(%1$s)\\.|schema\\s*=\\s*\"(%1$s)\""
            .formatted(names));
  }

  private static List<Path> filesUnder(Path folder, String ending) {
    try (Stream<Path> files = Files.walk(folder)) {
      return files.filter(file -> file.toString().endsWith(ending)).toList();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static String read(Path file) {
    try {
      return Files.readString(file);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
