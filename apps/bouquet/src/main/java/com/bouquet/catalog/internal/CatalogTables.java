package com.bouquet.catalog.internal;

import com.bouquet.catalog.internal.CatalogProblems.Kind;
import com.bouquet.catalog.internal.CatalogProblems.Line;
import com.bouquet.catalog.internal.CatalogProblems.Product;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/** 表の変更（V5）が当たる前の商品の表を、Spring を使わずに読み書きします。 */
record CatalogTables(Connection connection) {

  private static final String PRODUCTS =
      """
      select 'ITEM' as kind, item_id as id, name from catalog.item
      union all select 'BOUQUET', bouquet_id, name from catalog.bouquet
      order by kind desc, id
      """;

  private static final String LINES =
      """
      select c.bouquet_id, b.name as bouquet_name, c.line_no, c.item_id, i.name as item_name,
        c.quantity
      from catalog.bouquet_component c
      join catalog.bouquet b using (bouquet_id)
      join catalog.item i using (item_id)
      where ? in (0, c.bouquet_id)
      order by c.bouquet_id, c.line_no
      """;

  private static final long EVERY_BOUQUET = 0;

  /** 待つ長さの上限を、アプリと同じにします。 */
  void limitWaiting() throws SQLException {
    execute("set lock_timeout = '2s'");
    execute("set statement_timeout = '5s'");
  }

  /** 商品の表と、表の変更の記録があるかどうかです。 */
  boolean exist() throws SQLException {
    return isTrue(
        """
        select to_regclass('public.flyway_schema_history') is not null
          and to_regclass('catalog.item') is not null
          and to_regclass('catalog.bouquet') is not null
          and to_regclass('catalog.bouquet_component') is not null
        """);
  }

  /** 番号 5 の表の変更（V5）が、当たっているかどうかです。 */
  boolean isUpgraded() throws SQLException {
    return isTrue(
        """
        select exists (
          select 1 from public.flyway_schema_history where version = '5' and success)
        """);
  }

  /** 読むことはできるまま、ほかの保存を待たせます。 */
  void holdOthers() throws SQLException {
    execute(
        """
        lock table catalog.item, catalog.bouquet, catalog.bouquet_component
        in share row exclusive mode
        """);
  }

  List<Product> products() throws SQLException {
    List<Product> products = new ArrayList<>();
    try (Statement statement = connection.createStatement();
        ResultSet rows = statement.executeQuery(PRODUCTS)) {
      while (rows.next()) {
        products.add(
            new Product(
                Kind.valueOf(rows.getString("kind")), rows.getLong("id"), rows.getString("name")));
      }
    }
    return products;
  }

  List<Line> lines() throws SQLException {
    return linesOf(EVERY_BOUQUET);
  }

  List<Line> linesOf(long bouquetId) throws SQLException {
    List<Line> lines = new ArrayList<>();
    try (PreparedStatement statement = connection.prepareStatement(LINES)) {
      statement.setLong(1, bouquetId);
      try (ResultSet rows = statement.executeQuery()) {
        while (rows.next()) {
          lines.add(
              new Line(
                  new Product(
                      Kind.BOUQUET, rows.getLong("bouquet_id"), rows.getString("bouquet_name")),
                  rows.getInt("line_no") + 1,
                  new Product(Kind.ITEM, rows.getLong("item_id"), rows.getString("item_name")),
                  rows.getInt("quantity")));
        }
      }
    }
    return lines;
  }

  void rename(Product product, String name) throws SQLException {
    String sql =
        switch (product.kind()) {
          case ITEM -> "update catalog.item set name = ? where item_id = ?";
          case BOUQUET -> "update catalog.bouquet set name = ? where bouquet_id = ?";
        };
    try (PreparedStatement statement = connection.prepareStatement(sql)) {
      statement.setString(1, name);
      statement.setLong(2, product.id());
      statement.executeUpdate();
    }
  }

  /** 行を 1 つ外します。番号を減らす更新は途中で主キーがぶつかりうるので、後ろの行は消してから入れ直します。 */
  void remove(Line target, List<Line> lines) throws SQLException {
    long bouquetId = target.bouquet().id();
    try (PreparedStatement delete =
            connection.prepareStatement(
                "delete from catalog.bouquet_component where bouquet_id = ? and line_no >= ?");
        PreparedStatement insert =
            connection.prepareStatement(
                """
                insert into catalog.bouquet_component (bouquet_id, line_no, item_id, quantity)
                values (?, ?, ?, ?)
                """)) {
      delete.setLong(1, bouquetId);
      delete.setInt(2, target.number() - 1);
      delete.executeUpdate();
      for (Line line : lines) {
        if (line.number() > target.number()) {
          // 表の番号は 0 からなので、1 つ前の行は 2 を引いた番号になる
          insert.setLong(1, bouquetId);
          insert.setInt(2, line.number() - 2);
          insert.setLong(3, line.item().id());
          insert.setInt(4, line.quantity());
          insert.executeUpdate();
        }
      }
    }
  }

  void commit() throws SQLException {
    connection.commit();
  }

  private void execute(String sql) throws SQLException {
    try (Statement statement = connection.createStatement()) {
      statement.execute(sql);
    }
  }

  private boolean isTrue(String sql) throws SQLException {
    try (Statement statement = connection.createStatement();
        ResultSet answer = statement.executeQuery(sql)) {
      return answer.next() && answer.getBoolean(1);
    }
  }
}
