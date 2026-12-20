package com.bouquet.catalog.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.SeparateDatabase;
import com.bouquet.testing.TestShop;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;

/** 表の変更が止まったときの 3 つの操作を、U2 の形のデータベースで確かめます（NFR8.22）。 */
@Tag("u3")
class CatalogRepairTest extends DatabaseTest {

  private static final String FIND = "findCatalogProblems";
  private static final String RENAME = "renameProduct";
  private static final String REMOVE = "removeDuplicateLine";

  @Autowired private Environment environment;

  private SeparateDatabase database;
  private JdbcTemplate old;
  private TestShop shop;

  @BeforeEach
  void U2_の形のデータベースを別に作る() {
    database = new SeparateDatabase(jdbc, environment);
    old = database.jdbc();
    shop = new TestShop(old);
  }

  @AfterEach
  void 別に作ったデータベースを消す() {
    database.close();
  }

  @Test
  void 探す操作は_3_種類の合わない商品を_1_回ですべて出し_何も変えない() throws SQLException {
    database.migrateTo("4");
    spoil();
    List<String> before = rows();

    Outcome found = run(FIND);

    assertThat(found.status()).isZero();
    assertThat(found.text())
        .contains("単品 1「　赤バラ」 前：U+3000")
        .contains("花束 2「春の花束 」 後ろ：U+0020")
        .contains("単品 1「　赤バラ」、単品 2「赤バラ」")
        .contains("花束 1「春の花束」、花束 2「春の花束 」")
        .contains("花束 1「春の花束」 単品 2「赤バラ」 1 行目（数量 10）、3 行目（数量 3）")
        .contains("合わない商品：5 件", RENAME, REMOVE)
        .doesNotContain("カスミソウ");
    assertThat(rows()).isEqualTo(before);
  }

  @Test
  void 探して直すと_合わない商品がなくなり_V5_が最後まで進む() throws SQLException {
    database.migrateTo("4");
    spoil();

    assertThat(run(RENAME, "item", "1", "白バラ").status()).isZero();
    Outcome renamed = run(RENAME, "bouquet", "2", " 夏の花束 ");
    assertThat(renamed.status()).isZero();
    assertThat(renamed.text()).contains("直す前：花束 2「春の花束 」", "直した後：花束 2「夏の花束」");
    Outcome removed = run(REMOVE, "1", "3", "2");
    assertThat(removed.status()).isZero();
    assertThat(removed.text())
        .contains("直す前：花束 1「春の花束」 1 行目 赤バラ 10、2 行目 カスミソウ 5、3 行目 赤バラ 3")
        .contains("直した後：花束 1「春の花束」 1 行目 赤バラ 10、2 行目 カスミソウ 5");

    assertThat(run(FIND).text()).contains("合わない商品はありません");
    assertThat(database.migrateTo("5")).isEqualTo(1);
    // 探す操作は、V5 の後も動く
    assertThat(run(FIND)).isEqualTo(new Outcome(0, "合わない商品はありません\n"));
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      value = {
        "item | 3 | 菊 | 探す操作に出ていない",
        "item | 99 | 菊 | 探す操作に出ていない",
        "item | x | 菊 | 番号",
        "vase | 1 | 菊 | item か bouquet",
        "item | 1 | '　' | 入力してください",
        "item | 1 | 赤\tバラ | 使えない文字",
        "item | 1 | '　カスミソウ ' | 同じ名前",
        "item | 1 | 赤バラ | 同じ名前"
      })
  void 名前を直す操作は_決まりに合わない直し方を断り_何も変えない(String kind, String id, String newName, String reason)
      throws SQLException {
    database.migrateTo("4");
    spoil();
    List<String> before = rows();

    Outcome refused = run(RENAME, kind, id, newName);

    assertThat(refused.status()).isEqualTo(1);
    assertThat(refused.text()).contains(reason);
    assertThat(rows()).isEqualTo(before);
  }

  @Test
  void 長すぎる名前と_足りない引数と_知らない操作を断る() throws SQLException {
    database.migrateTo("4");
    spoil();

    assertThat(run(RENAME, "item", "1", "花".repeat(101)).text()).contains("100 文字以内");
    assertThat(run(RENAME, "item", "1").status()).isEqualTo(1);
    assertThat(run("deleteAll").status()).isEqualTo(1);
    assertThat(run().status()).isEqualTo(1);
  }

  @ParameterizedTest
  @CsvSource({
    "1, 2, 3, ほかにありません", // 重なっていない行
    "1, 3, 3, 単品の番号が違います", // 行がずれた後の、古い番号
    "1, 4, 2, その行はありません",
    "1, 0, 2, 行の番号",
    "9, 1, 2, その行はありません"
  })
  void 行を外す操作は_重なっていない行と_合わない番号を断る(String bouquet, String line, String item, String reason)
      throws SQLException {
    database.migrateTo("4");
    spoil();
    List<String> before = rows();

    Outcome refused = run(REMOVE, bouquet, line, item);

    assertThat(refused.status()).isEqualTo(1);
    assertThat(refused.text()).contains(reason);
    assertThat(rows()).isEqualTo(before);
  }

  @Test
  void 五十行の途中を外しても_表の中の並びによらず_ほかの行の順番は変わらない() throws SQLException {
    database.migrateTo("4");
    long bouquetId = shop.bouquet("五十の花束", 5000);
    old.update("delete from catalog.bouquet_component");
    for (int line = 49; line >= 0; line--) {
      long itemId = line == 20 ? 1 : shop.item("花" + line);
      if (line == 10) {
        old.update("insert into catalog.bouquet_component values (?, 10, 1, 7)", bouquetId);
      } else {
        old.update(
            "insert into catalog.bouquet_component values (?, ?, ?, ?)",
            bouquetId,
            line,
            itemId,
            line + 1);
      }
    }
    List<Integer> expected = quantities();
    assertThat(expected).hasSize(50);
    expected.remove(20);

    Outcome removed = run(REMOVE, String.valueOf(bouquetId), "21", "1");

    assertThat(removed.status()).as(removed.text()).isZero();
    assertThat(quantities()).isEqualTo(expected);
    assertThat(
            old.queryForObject("select max(line_no) from catalog.bouquet_component", Integer.class))
        .isEqualTo(48);
  }

  @Test
  void 途中で失敗すると_何も変わらず_決まりの名前と_SQL_State_だけを出す() throws SQLException {
    database.migrateTo("4");
    spoil();
    old.execute(
        "alter table catalog.bouquet_component add constraint broken check (line_no <> 1) not valid");
    old.execute("alter table catalog.item add constraint no_white check (name <> '白バラ')");
    List<String> before = rows();

    // 1 行目を外すと、後ろの行を 2 行目へ入れ直す所で失敗する
    Outcome removed = run(REMOVE, "1", "1", "2");
    Outcome renamed = run(RENAME, "item", "1", "白バラ");

    assertThat(removed.status()).isEqualTo(1);
    assertThat(removed.text()).contains("決まりの名前：broken", "SQL State：23514");
    assertThat(renamed.status()).isEqualTo(1);
    assertThat(renamed.text()).contains("決まりの名前：no_white").doesNotContain("白バラ", "赤バラ");
    assertThat(rows()).isEqualTo(before);
  }

  @Test
  void ほかの人が保存している間は_2_秒で失敗し_何も変えない() throws SQLException {
    database.migrateTo("4");
    spoil();
    try (Connection other = database.dataSource().getConnection()) {
      other.setAutoCommit(false);
      other.createStatement().execute("update catalog.item set lead_time_days = 9");

      Outcome renamed = run(RENAME, "item", "1", "白バラ");

      assertThat(renamed.status()).isEqualTo(1);
      assertThat(renamed.text()).contains("決まりの名前：なし", "SQL State：55P03");
      other.rollback();
    }
  }

  @Test
  void V5_の後は_直す操作を断り_表がなければ_どの操作も失敗する() throws SQLException {
    assertThat(run(FIND)).isEqualTo(new Outcome(1, "商品の表がありません\n"));
    assertThat(run(RENAME, "item", "1", "菊")).isEqualTo(new Outcome(1, "商品の表がありません\n"));

    database.migrateTo("5");
    shop.bouquet("春の花束", 3000);

    assertThat(run(RENAME, "item", "1", "菊").text()).contains("画面から直してください");
    assertThat(run(REMOVE, "1", "1", "1").text()).contains("画面から直してください");
    assertThat(run(RENAME, "item", "1", "菊").status()).isEqualTo(1);
  }

  /** 3 種類の合わない商品を、同時に入れます。単品 3 だけが、決まりに合っています。 */
  private void spoil() {
    shop.item("　赤バラ");
    shop.item("赤バラ");
    shop.item("カスミソウ");
    old.update(
        """
        insert into catalog.bouquet (name, price, sale_status)
        values ('春の花束', 3000, 'ON_SALE'), ('春の花束 ', 4000, 'STOPPED')
        """);
    old.update(
        """
        insert into catalog.bouquet_component (bouquet_id, line_no, item_id, quantity)
        values (1, 2, 2, 3), (1, 1, 3, 5), (1, 0, 2, 10), (2, 0, 3, 1)
        """);
  }

  private List<String> rows() {
    return old.queryForList(
        """
        select to_jsonb(i)::text from catalog.item i
        union all select to_jsonb(b)::text from catalog.bouquet b
        union all select to_jsonb(c)::text from catalog.bouquet_component c order by 1
        """,
        String.class);
  }

  private List<Integer> quantities() {
    return old.queryForList(
        "select quantity from catalog.bouquet_component order by line_no", Integer.class);
  }

  private Outcome run(String... arguments) throws SQLException {
    ByteArrayOutputStream text = new ByteArrayOutputStream();
    try (Connection connection = database.dataSource().getConnection();
        PrintStream out = new PrintStream(text, true, StandardCharsets.UTF_8)) {
      int status = CatalogRepair.run(connection, out, arguments);
      return new Outcome(status, text.toString(StandardCharsets.UTF_8));
    }
  }

  private record Outcome(int status, String text) {}
}
