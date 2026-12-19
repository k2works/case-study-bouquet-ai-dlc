package com.bouquet.testing;

import org.springframework.jdbc.core.JdbcTemplate;

/** 表への追加を、データベースの中で失敗させます。閉じると元に戻ります。故障の文章には、行の値をすべて入れます。 */
public final class BrokenInsert implements AutoCloseable {

  private final JdbcTemplate jdbc;
  private final String table;

  /**
   * 失敗させ始めます。
   *
   * @param condition 失敗させる行の条件。追加する行は new で指す
   */
  public BrokenInsert(JdbcTemplate jdbc, String table, String condition) {
    this.jdbc = jdbc;
    this.table = table;
    jdbc.execute(
        """
        create or replace function public.break_insert() returns trigger language plpgsql as
        $$ begin raise exception 'こわしました: %', new; end $$
        """);
    jdbc.execute(
        "create trigger break_insert before insert on %s for each row when (%s) %s"
            .formatted(table, condition, "execute function public.break_insert()"));
  }

  @Override
  public void close() {
    jdbc.execute("drop trigger break_insert on " + table);
    jdbc.execute("drop function public.break_insert()");
  }
}
