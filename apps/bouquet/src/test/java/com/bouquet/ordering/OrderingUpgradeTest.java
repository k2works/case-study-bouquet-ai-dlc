package com.bouquet.ordering;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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

/** V5 までの形のデータベースに V6 を当てたときの、データの残り方、止まり方、戻し方を確かめます（NFR8.35、NFR8.36）。 */
@Tag("u4")
class OrderingUpgradeTest extends DatabaseTest {

  private static final String U3 = "5";
  private static final String U4 = "6";

  private static final List<String> U3_SCRIPTS =
      List.of(
          "V1__accounts.sql",
          "V2__catalog.sql",
          "V3__ordering.sql",
          "V4__login_protection.sql",
          "V5__catalog_revision.sql");

  @Autowired private Environment environment;

  @TempDir private Path scripts;

  private SeparateDatabase database;
  private JdbcTemplate old;
  private TestShop shop;

  @BeforeEach
  void V5_までの形のデータベースを別に作る() {
    database = new SeparateDatabase(jdbc, environment);
    old = database.jdbc();
    shop = new TestShop(old);
    database.migrateTo(U3);
  }

  @AfterEach
  void 別に作ったデータベースを消す() {
    database.close();
  }

  @Test
  void 受注と構成がそのまま読め_取り消しの_3_列は空で入る() {
    shop.orders(3);
    List<String> before = rows();

    assertThat(database.migrateTo(U4)).isEqualTo(1);

    assertThat(rows()).isEqualTo(before).hasSize(6);
    assertThat(
            old.queryForObject(
                """
                select count(*) from ordering.customer_order
                where cancelled_at is null and cancelled_by_staff_id is null
                  and cancelled_by_name is null and status = 'ACCEPTED'
                """,
                Long.class))
        .isEqualTo(3);
  }

  @ParameterizedTest
  @CsvSource(
      quoteCharacter = '"',
      value = {
        "customer_order_submission_key_key, 23505,"
            + " \"update ordering.customer_order set submission_key = 'same'\"",
        "customer_order_cancel_consistent, 23514,"
            + " \"update ordering.customer_order set status = 'CANCELLED' where order_number = 1\""
      })
  void 合わない受注があると止まり_表もデータも変わらない(String constraint, String state, String spoil) {
    shop.orders(3);
    old.update(spoil);
    List<String> before = rows();

    assertThatThrownBy(() -> database.migrateTo(U4))
        .isInstanceOf(FlywayException.class)
        .satisfies(failure -> assertThat(sqlStateOf(failure)).isEqualTo(state))
        .extracting(ViolatedConstraint::nameIn)
        .asInstanceOf(InstanceOfAssertFactories.optional(String.class))
        .contains(constraint);

    assertThat(rows()).isEqualTo(before);
    assertThat(
            old.queryForObject(
                """
                select count(*) from information_schema.columns
                where table_schema = 'ordering' and column_name like 'cancelled%'
                """,
                Long.class))
        .isZero();
  }

  @Test
  void 止まったときの文章には_重なった数だけが入り_番号の値は入らない() {
    shop.orders(4);
    old.update(
        "update ordering.customer_order set submission_key = 'ひみつの番号' where order_number <= 3");

    assertThatThrownBy(() -> database.migrateTo(U4))
        .hasStackTraceContaining("重なった数：1")
        .satisfies(failure -> assertThat(textsOf(failure)).doesNotContain("ひみつの番号"));
  }

  @Test
  void 索引は_4_つ足される() {
    database.migrateTo(U4);

    assertThat(
            old.queryForList(
                "select indexname from pg_indexes where schemaname = 'ordering'", String.class))
        .contains(
            "customer_order_shipping_order_index",
            "customer_order_delivery_date_index",
            "customer_order_shipping_status_index",
            "order_submission_issued_at_index");
  }

  @Test
  void もう一度動かしても変わらない() {
    database.migrateTo(U4);

    assertThat(database.migrateTo(U4)).isZero();
  }

  @Test
  void U3_の版に戻しても_表の手順が止まらず_受注を入れられる() throws IOException {
    database.migrateTo(U4);

    assertThat(u3Version().migrate().migrationsExecuted).isZero();
    shop.orders(2);

    assertThat(
            old.queryForObject(
                "select count(*) from ordering.customer_order where cancelled_at is null",
                Long.class))
        .isEqualTo(2);
  }

  /** V5 までの手順しか知らない版です。 */
  private Flyway u3Version() throws IOException {
    for (String script : U3_SCRIPTS) {
      try (InputStream content = getClass().getResourceAsStream("/db/migration/" + script)) {
        Files.copy(content, scripts.resolve(script));
      }
    }
    return Flyway.configure()
        .dataSource(database.dataSource())
        .locations("filesystem:" + scripts.toAbsolutePath())
        .load();
  }

  private static String sqlStateOf(Throwable failure) {
    for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
      if (cause instanceof java.sql.SQLException sql && sql.getSQLState() != null) {
        return sql.getSQLState();
      }
    }
    return "なし";
  }

  private static String textsOf(Throwable failure) {
    StringBuilder text = new StringBuilder();
    for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
      text.append(cause.getMessage());
    }
    return text.toString();
  }

  /** V6 で足した項目を除いた、すべての行です。 */
  private List<String> rows() {
    List<String> rows = new ArrayList<>();
    for (String table : List.of("ordering.customer_order", "ordering.customer_order_component")) {
      rows.addAll(
          old.queryForList(
              "select (to_jsonb(t) - 'cancelled_at' - 'cancelled_by_staff_id' - 'cancelled_by_name')::text as line from %s t order by line"
                  .formatted(table),
              String.class));
    }
    return rows;
  }
}
