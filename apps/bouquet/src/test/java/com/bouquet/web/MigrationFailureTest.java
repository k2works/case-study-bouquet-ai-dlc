package com.bouquet.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bouquet.BouquetApplication;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.SeparateDatabase;
import com.bouquet.testing.TestPostgres;
import com.bouquet.testing.TestShop;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.core.env.Environment;

/** 表の変更が止まったときの案内を確かめます（NFR10.12）。 */
@Tag("u3")
@ExtendWith(OutputCaptureExtension.class)
class MigrationFailureTest extends DatabaseTest {

  private static final Path RUNBOOK =
      Path.of("../../docs/operation/bouquet/アプリケーション開発環境セットアップ手順書.md");

  @Autowired private Environment environment;

  @ParameterizedTest
  @CsvSource(
      quoteCharacter = '"',
      value = {
        "item_name_trimmed, 23514, update catalog.item set name = name || ' '",
        "bouquet_name_trimmed, 23514, update catalog.bouquet set name = name || ' '",
        "item_name_key, 23505, update catalog.item set name = 'ひみつの花'",
        "bouquet_name_key, 23505, update catalog.bouquet set name = 'ひみつの花'",
        "bouquet_component_item_key, 23505,"
            + " \"insert into catalog.bouquet_component values (1, 1, 1, 3)\""
      })
  void 合わない商品があると始まらず_決まりの名前を案内し_商品の名前は出さない(
      String constraint, String state, String spoil, CapturedOutput output) {
    try (SeparateDatabase database = new SeparateDatabase(jdbc, environment)) {
      database.migrateTo("4");
      TestShop shop = new TestShop(database.jdbc());
      shop.bouquet("ひみつの花束", 5000);
      shop.bouquet("ひみつの贈り物", 3000);
      database.jdbc().update(spoil);

      assertThatThrownBy(() -> start(database)).isInstanceOf(Exception.class);

      assertThat(output.getAll())
          .contains("データベースの表の変更が止まりました")
          .contains("決まりの名前：" + constraint, "SQL State：" + state, "「表の変更が止まったとき」")
          .doesNotContain("ひみつ", "insert into", "alter table");
    }
  }

  @ParameterizedTest
  @CsvSource(
      quoteCharacter = '"',
      value = {
        "customer_order_submission_key_key, 23505, 重なった数：1,"
            + " update ordering.customer_order set submission_key = 'ひみつの番号' where order_number <= 2",
        "customer_order_cancel_consistent, 23514, 取消の受注の数：1,"
            + " update ordering.customer_order set status = 'CANCELLED' where order_number = 1"
      })
  @Tag("u4")
  void 受注の表の変更が止まると_決まりの名前と数だけを案内し_番号の値は出さない(
      String constraint, String state, String count, String spoil, CapturedOutput output) {
    try (SeparateDatabase database = new SeparateDatabase(jdbc, environment)) {
      database.migrateTo("5");
      new TestShop(database.jdbc()).orders(3);
      database.jdbc().update(spoil);

      assertThatThrownBy(() -> start(database)).isInstanceOf(Exception.class);

      assertThat(output.getAll())
          .contains("データベースの表の変更が止まりました")
          .contains("決まりの名前：" + constraint, "SQL State：" + state, count, "「表の変更が止まったとき」")
          .doesNotContain("ひみつ", "key-1", "insert into", "alter table");
    }
  }

  @Test
  void 決まりに当たったのではない失敗では_決まりの名前をなしとする() {
    String text =
        new MigrationFailureAnalyzer()
            .analyze(new IllegalStateException(new FlywayException("例外の文章")))
            .getDescription();

    assertThat(text).contains("決まりの名前：なし", "SQL State：なし").doesNotContain("例外の文章");
  }

  @Test
  void 案内の見出しは_手順書にある() throws IOException {
    assertThat(Files.readAllLines(RUNBOOK))
        .filteredOn(line -> line.startsWith("#"))
        .anyMatch(line -> line.endsWith(MigrationFailureAnalyzer.RUNBOOK_HEADING));
  }

  private static void start(SeparateDatabase database) {
    new SpringApplicationBuilder(BouquetApplication.class)
        .profiles("test")
        .properties("spring.jmx.enabled=false")
        .properties("spring.datasource.url=" + database.url())
        .properties("spring.datasource.username=" + database.user())
        .properties("spring.datasource.password=" + database.password())
        .properties(TestPostgres.LOGIN_FAILURE_KEY_SETTING + "=" + TestPostgres.LOGIN_FAILURE_KEY)
        .run()
        .close();
  }
}
