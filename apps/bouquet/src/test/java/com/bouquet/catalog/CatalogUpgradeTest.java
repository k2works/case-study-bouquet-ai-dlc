package com.bouquet.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bouquet.shared.InputCheck;
import com.bouquet.shared.ViolatedConstraint;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.SeparateDatabase;
import com.bouquet.testing.TestShop;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;

/** U2 の形のデータベースに V5 を当てたときの、データの残り方、止まり方、戻し方を確かめます（NFR8.21、NFR8.22）。 */
@Tag("u3")
class CatalogUpgradeTest extends DatabaseTest {

  private static final String U2 = "4";
  private static final String U3 = "5";

  private static final List<String> U2_SCRIPTS =
      List.of(
          "V1__accounts.sql", "V2__catalog.sql", "V3__ordering.sql", "V4__login_protection.sql");

  private static final List<String> TABLES =
      List.of(
          "accounts.customer",
          "catalog.item",
          "catalog.bouquet",
          "catalog.bouquet_component",
          "ordering.customer_order",
          "ordering.customer_order_component");

  @Autowired private Environment environment;

  @TempDir private Path scripts;

  private SeparateDatabase database;
  private JdbcTemplate old;
  private TestShop shop;

  @BeforeEach
  void U2_の形のデータベースを別に作る() {
    database = new SeparateDatabase(jdbc, environment);
    old = database.jdbc();
    shop = new TestShop(old);
    database.migrateTo(U2);
  }

  @AfterEach
  void 別に作ったデータベースを消す() {
    database.close();
  }

  @Test
  void 商品と会員と受注がそのまま読め_更新の回数は_1_になる() {
    shop.bouquet("記念日のバラ", 5000);
    shop.orders(2);
    old.update(
        """
        insert into accounts.customer (name, email, phone, password_hash)
        values ('例 太郎', 'taro@example.com', '000-0000-0001', 'x')
        """);
    List<String> before = rows();

    assertThat(database.migrateTo(U3)).isEqualTo(1);

    assertThat(rows()).isEqualTo(before).hasSize(8);
    assertThat(old.queryForList("select revision from catalog.item", Integer.class))
        .containsExactly(1);
    assertThat(old.queryForList("select revision from catalog.bouquet", Integer.class))
        .containsExactly(1);
  }

  @ParameterizedTest
  @CsvSource(
      quoteCharacter = '"',
      value = {
        "item_name_trimmed, update catalog.item set name = name || chr(12288)",
        "bouquet_name_trimmed, update catalog.bouquet set name = ' ' || name",
        "item_name_key, update catalog.item set name = '赤バラ'",
        "bouquet_name_key, update catalog.bouquet set name = '赤バラ'",
        "bouquet_component_item_key, \"insert into catalog.bouquet_component values (1, 1, 1, 3)\""
      })
  void 合わない商品があると止まり_表もデータも変わらない(String constraint, String spoil) {
    shop.bouquet("記念日のバラ", 5000);
    shop.bouquet("春の花束", 3000);
    old.update(spoil);
    List<String> before = rows();

    assertThatThrownBy(() -> database.migrateTo(U3))
        .isInstanceOf(FlywayException.class)
        .extracting(ViolatedConstraint::nameIn)
        .asInstanceOf(InstanceOfAssertFactories.optional(String.class))
        .contains(constraint);

    assertThat(rows()).isEqualTo(before);
    assertThat(
            old.queryForObject(
                """
                select count(*) from information_schema.columns
                where table_schema = 'catalog' and column_name = 'revision'
                """,
                Long.class))
        .isZero();
  }

  @Test
  void すべての空白の文字で_入力の検査と表の決まりの判断が同じになる() {
    database.migrateTo(U3);
    List<Integer> spacesInDatabase =
        old.queryForList(
            """
            select code from generate_series(1, 65535) code
            where code not between 55296 and 57343
              and chr(code) || 'a' || chr(code)
                <> btrim(chr(code) || 'a' || chr(code), (
                  select substring(pg_get_constraintdef(oid) from '''(.+)''') from pg_constraint
                  where conname = 'item_name_trimmed'))
            order by code
            """,
            Integer.class);
    List<Integer> spacesInProgram =
        IntStream.rangeClosed(1, 65535)
            .filter(code -> !Character.isSurrogate((char) code))
            .filter(code -> InputCheck.strip((char) code + "a").equals("a"))
            .boxed()
            .toList();

    assertThat(spacesInProgram).isNotEmpty();
    assertThat(spacesInDatabase).isEqualTo(spacesInProgram);
    assertThat(
            old.queryForObject(
                """
                select count(distinct substring(pg_get_constraintdef(oid) from '''(.+)'''))
                from pg_constraint where conname in ('item_name_trimmed', 'bouquet_name_trimmed')
                """,
                Long.class))
        .isEqualTo(1);
  }

  @Test
  void U2_の版に戻しても_表の手順が止まらず_商品を登録できる() throws IOException {
    database.migrateTo(U3);

    assertThat(u2Version().migrate().migrationsExecuted).isZero();
    shop.bouquet("記念日のバラ", 5000);

    assertThat(old.queryForObject("select revision from catalog.bouquet", Integer.class))
        .isEqualTo(1);
  }

  /** V4 までの手順しか知らない版です。 */
  private Flyway u2Version() throws IOException {
    for (String script : U2_SCRIPTS) {
      try (InputStream content = getClass().getResourceAsStream("/db/migration/" + script)) {
        Files.copy(content, scripts.resolve(script));
      }
    }
    return Flyway.configure()
        .dataSource(database.dataSource())
        .locations("filesystem:" + scripts.toAbsolutePath())
        .load();
  }

  /** U3 で足した項目を除いた、すべての行です。 */
  private List<String> rows() {
    List<String> rows = new ArrayList<>();
    for (String table : TABLES) {
      rows.addAll(
          old.queryForList(
              "select (to_jsonb(t) - 'revision')::text as line from %s t order by line"
                  .formatted(table),
              String.class));
    }
    return rows;
  }
}
