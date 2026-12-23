package com.bouquet;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.testing.DatabaseTest;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** 番号の付いた手順で、空のデータベースから表ができることを確かめます（NFR8.6、NFR7.1）。 */
@Tag("u1")
class MigrationTest extends DatabaseTest {

  @Autowired private Flyway flyway;

  @Test
  void 空のデータベースから_14_個の表と通し番号ができる() {
    assertThat(
            jdbc.queryForList(
                """
                select table_schema || '.' || table_name from information_schema.tables
                where table_schema not in ('pg_catalog', 'information_schema', 'public')
                """,
                String.class))
        .containsExactlyInAnyOrder(
            "accounts.staff_member",
            "accounts.staff_role",
            "accounts.customer",
            "accounts.login_session",
            "accounts.login_failure",
            "catalog.item",
            "catalog.bouquet",
            "catalog.bouquet_component",
            "ordering.order_submission",
            "ordering.customer_order",
            "ordering.customer_order_component",
            "inventory.item_stock",
            "inventory.stock_lot",
            "inventory.expected_arrival");
    assertThat(jdbc.queryForObject("select nextval('ordering.order_number_seq')", Long.class))
        .isEqualTo(1L);
  }

  @Test
  void もう一度動かしても変わらない() {
    assertThat(flyway.info().applied()).hasSize(7);
    assertThat(flyway.migrate().migrationsExecuted).isZero();
  }

  @Test
  void スキーマをまたぐ外部キーを作らない() {
    assertThat(
            jdbc.queryForList(
                """
                select c.conname from pg_constraint c
                  join pg_class source on source.oid = c.conrelid
                  join pg_class target on target.oid = c.confrelid
                where c.contype = 'f' and source.relnamespace <> target.relnamespace
                """,
                String.class))
        .isEmpty();
  }

  @Test
  void 個人情報の列があるのは_得意先とスタッフと受注だけである() {
    assertThat(
            jdbc.queryForList(
                """
                select distinct table_schema || '.' || table_name from information_schema.columns
                where table_schema in ('accounts', 'catalog', 'ordering')
                  and column_name ~ '(email|phone|address|password|message|orderer|recipient)'
                  -- 鍵を混ぜて変えた値なので、誰のアドレスかは読めない（NFR4.10）
                  and (table_name, column_name) <> ('login_failure', 'email_key')
                """,
                String.class))
        .containsExactlyInAnyOrder(
            "accounts.staff_member", "accounts.customer", "ordering.customer_order");
  }
}
