package com.bouquet.ordering.internal;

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

/** 表の変更（V6）が止まったときの 2 つの操作を、V5 の形のデータベースで確かめます（NFR8.36、NFR10.18）。 */
@Tag("u4")
class OrderingRepairTest extends DatabaseTest {

  private static final String FIND = "findDuplicateSubmissions";
  private static final String REISSUE = "reissueSubmissionKey";

  @Autowired private Environment environment;

  private SeparateDatabase database;
  private JdbcTemplate old;
  private TestShop shop;

  @BeforeEach
  void V5_の形のデータベースを別に作る() {
    database = new SeparateDatabase(jdbc, environment);
    old = database.jdbc();
    shop = new TestShop(old);
  }

  @AfterEach
  void 別に作ったデータベースを消す() {
    database.close();
  }

  /** 受注 1、3、5 が同じ番号、2、4 が別の同じ番号で、6 は重ならない形にします。 */
  private void spoil() {
    database.migrateTo("5");
    shop.orders(6);
    old.update(
        "update ordering.customer_order set submission_key = 'ひみつ-a' where order_number in (1, 3, 5)");
    old.update(
        "update ordering.customer_order set submission_key = 'ひみつ-b' where order_number in (2, 4)");
  }

  @Test
  void 探す操作は_重なりのある組をすべて出し_番号の値を出さず_何も変えない() throws SQLException {
    spoil();
    List<String> before = rows();

    Outcome found = run(FIND);

    assertThat(found.status()).isZero();
    assertThat(found.text())
        .contains("組 1：注文番号 00001 受付 2026/12/21 10:00:00、状態 受注済")
        .contains("組 1：注文番号 00003", "組 1：注文番号 00005")
        .contains("組 2：注文番号 00002", "組 2：注文番号 00004")
        .contains("重なっている組：2 組", REISSUE)
        .doesNotContain("注文番号 00006", "ひみつ");
    assertThat(rows()).isEqualTo(before);
  }

  @Test
  void 重なりがなければ_そう出す() throws SQLException {
    database.migrateTo("5");
    shop.orders(2);

    assertThat(run(FIND)).isEqualTo(new Outcome(0, "重なりはありません\n"));
  }

  @Test
  void 探して付け替えると_重なりがなくなり_V6_が最後まで進み_発行の記録は増えない() throws SQLException {
    spoil();
    String receivedAt = receivedAtOf(3);

    Outcome reissued = run(REISSUE, "3", "1");
    assertThat(reissued.status()).as(reissued.text()).isZero();
    assertThat(reissued.text())
        .contains("直す前：注文番号 00003 受付 " + receivedAt)
        .contains("直した後：注文番号 00003 受付 " + receivedAt, "組 1 の残り：2 件");
    // 組が 1 件になると組の番号が詰まるので、後ろの組から直す
    assertThat(run(REISSUE, "4", "2").status()).isZero();
    assertThat(run(REISSUE, "5", "1").status()).isZero();

    assertThat(run(FIND).text()).contains("重なりはありません");
    assertThat(
            old.queryForObject(
                "select submission_key from ordering.customer_order where order_number = 3",
                String.class))
        .isEqualTo("reissued-3");
    assertThat(old.queryForObject("select count(*) from ordering.order_submission", Integer.class))
        .isZero();
    assertThat(database.migrateTo("6")).isEqualTo(1);
  }

  @ParameterizedTest
  @CsvSource({
    "99, 1, 探す操作に出ていない", // ない受注
    "6, 1, 探す操作に出ていない", // 重なっていない受注
    "2, 1, 探す操作に出ていない", // 別の組の受注
    "3, 9, 探す操作に出ていない", // ない組
    "x, 1, 番号",
    "3, 0, 番号"
  })
  void 付け替える操作は_探す操作に出ない受注と合わない番号を断り_何も変えない(String order, String group, String reason)
      throws SQLException {
    spoil();
    List<String> before = rows();

    Outcome refused = run(REISSUE, order, group);

    assertThat(refused.status()).isEqualTo(1);
    assertThat(refused.text()).contains(reason);
    assertThat(rows()).isEqualTo(before);
  }

  @Test
  void 組の最後の_1_件は付け替えず_組の番号が詰まった後の古い番号も断る() throws SQLException {
    spoil();
    assertThat(run(REISSUE, "4", "2").status()).isZero();
    List<String> before = rows();

    // 受注 2 は、もう重なっていない最後の 1 件
    assertThat(run(REISSUE, "2", "2").text()).contains("探す操作に出ていない");
    // 組 1 が残るので、組 2 はなくなった
    assertThat(run(REISSUE, "3", "2").text()).contains("探す操作に出ていない");
    assertThat(rows()).isEqualTo(before);
  }

  @Test
  void 付け替えた後の値が_ほかの受注の番号と重なるなら断る() throws SQLException {
    spoil();
    old.update(
        "update ordering.customer_order set submission_key = 'reissued-3' where order_number = 6");

    Outcome refused = run(REISSUE, "3", "1");

    assertThat(refused.status()).isEqualTo(1);
    assertThat(refused.text()).contains("ほかの受注が使っています");
  }

  @Test
  void 渡すものが足りないときと_知らない操作を断る() throws SQLException {
    spoil();

    assertThat(run(REISSUE, "3").status()).isEqualTo(1);
    assertThat(run(FIND, "1").status()).isEqualTo(1);
    assertThat(run("deleteAll").status()).isEqualTo(1);
    assertThat(run().status()).isEqualTo(1);
  }

  @Test
  void 途中で失敗すると_何も変わらず_決まりの名前と_SQL_State_だけを出す() throws SQLException {
    spoil();
    old.execute(
        "alter table ordering.customer_order add constraint broken"
            + " check (submission_key <> 'reissued-3') not valid");
    List<String> before = rows();

    Outcome reissued = run(REISSUE, "3", "1");

    assertThat(reissued.status()).isEqualTo(1);
    assertThat(reissued.text()).contains("決まりの名前：broken", "SQL State：23514").doesNotContain("ひみつ");
    assertThat(rows()).isEqualTo(before);
  }

  @Test
  void ほかの人が保存している間は_2_秒で失敗し_何も変えない() throws SQLException {
    spoil();
    try (Connection other = database.dataSource().getConnection()) {
      other.setAutoCommit(false);
      other.createStatement().execute("update ordering.customer_order set message = 'x'");

      Outcome reissued = run(REISSUE, "3", "1");

      assertThat(reissued.status()).isEqualTo(1);
      assertThat(reissued.text()).contains("SQL State：55P03");
      other.rollback();
    }
  }

  @Test
  void V6_の後は_付け替える操作を断り_探す操作は重なりがないと答え_表がなければ失敗する() throws SQLException {
    assertThat(run(FIND)).isEqualTo(new Outcome(1, "受注の表がありません\n"));
    assertThat(run(REISSUE, "1", "1")).isEqualTo(new Outcome(1, "受注の表がありません\n"));

    database.migrateTo("6");
    shop.orders(2);

    assertThat(run(REISSUE, "1", "1").text()).contains("表の変更は終わっています");
    assertThat(run(FIND)).isEqualTo(new Outcome(0, "重なりはありません\n"));
  }

  private String receivedAtOf(long orderNumber) {
    return old.queryForObject(
        """
        select to_char(received_at at time zone 'Asia/Tokyo', 'YYYY/MM/DD HH24:MI:SS')
        from ordering.customer_order where order_number = ?
        """,
        String.class,
        orderNumber);
  }

  private List<String> rows() {
    return old.queryForList(
        "select to_jsonb(o)::text from ordering.customer_order o order by 1", String.class);
  }

  private Outcome run(String... arguments) throws SQLException {
    ByteArrayOutputStream text = new ByteArrayOutputStream();
    try (Connection connection = database.dataSource().getConnection();
        PrintStream out = new PrintStream(text, true, StandardCharsets.UTF_8)) {
      int status = OrderingRepair.run(connection, out, arguments);
      return new Outcome(status, text.toString(StandardCharsets.UTF_8));
    }
  }

  private record Outcome(int status, String text) {}
}
