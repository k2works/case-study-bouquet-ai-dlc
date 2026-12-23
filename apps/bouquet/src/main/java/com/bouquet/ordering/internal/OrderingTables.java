package com.bouquet.ordering.internal;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/** 表の変更（V6）が当たる前の受注の表を、Spring を使わずに読み書きします。確定用の番号の値は、読みません。 */
record OrderingTables(Connection connection) {

  private static final DateTimeFormatter RECEIVED =
      DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm:ss");
  private static final ZoneId JAPAN = ZoneId.of("Asia/Tokyo");

  /** 確定用の番号が重なっている受注です。組の番号は、組の中でいちばん小さい注文番号の順です。 */
  private static final String DUPLICATES =
      """
      select o.order_number, o.received_at, o.status,
        dense_rank() over (order by g.first_number) as group_no, g.members
      from ordering.customer_order o
      join (
        select submission_key, min(order_number) as first_number, count(*) as members
        from ordering.customer_order group by submission_key having count(*) > 1
      ) g on g.submission_key = o.submission_key
      order by group_no, o.order_number
      """;

  /** 待つ長さの上限を、アプリと同じにします。 */
  void limitWaiting() throws SQLException {
    execute("set lock_timeout = '2s'");
    execute("set statement_timeout = '5s'");
  }

  /** 受注の表と、表の変更の記録があるかどうかです。 */
  boolean exist() throws SQLException {
    return isTrue(
        """
        select to_regclass('public.flyway_schema_history') is not null
          and to_regclass('ordering.customer_order') is not null
        """);
  }

  /** 番号 6 の表の変更（V6）が、当たっているかどうかです。 */
  boolean isUpgraded() throws SQLException {
    return isTrue(
        """
        select exists (
          select 1 from public.flyway_schema_history where version = '6' and success)
        """);
  }

  /** 読むことはできるまま、ほかの保存を待たせます。 */
  void holdOthers() throws SQLException {
    execute("lock table ordering.customer_order in share row exclusive mode");
  }

  /** 重なりのある受注を、組の番号と注文番号の順に返します。 */
  List<Duplicate> duplicates() throws SQLException {
    List<Duplicate> found = new ArrayList<>();
    try (Statement statement = connection.createStatement();
        ResultSet rows = statement.executeQuery(DUPLICATES)) {
      while (rows.next()) {
        found.add(
            new Duplicate(
                rows.getInt("group_no"),
                rows.getInt("members"),
                rows.getLong("order_number"),
                rows.getObject("received_at", OffsetDateTime.class),
                rows.getString("status")));
      }
    }
    return found;
  }

  /** この値の確定用の番号を、ほかの受注が持っているかどうかです。 */
  boolean keyTaken(String key) throws SQLException {
    try (PreparedStatement statement =
        connection.prepareStatement(
            "select exists (select 1 from ordering.customer_order where submission_key = ?)")) {
      statement.setString(1, key);
      try (ResultSet answer = statement.executeQuery()) {
        return answer.next() && answer.getBoolean(1);
      }
    }
  }

  void reissue(long orderNumber, String key) throws SQLException {
    try (PreparedStatement statement =
        connection.prepareStatement(
            "update ordering.customer_order set submission_key = ? where order_number = ?")) {
      statement.setString(1, key);
      statement.setLong(2, orderNumber);
      statement.executeUpdate();
    }
  }

  /** 受注の注文番号と受付日時を、表から読み直した文です。 */
  String textOf(long orderNumber) throws SQLException {
    try (PreparedStatement statement =
        connection.prepareStatement(
            "select order_number, received_at from ordering.customer_order where order_number = ?")) {
      statement.setLong(1, orderNumber);
      try (ResultSet row = statement.executeQuery()) {
        row.next();
        return Duplicate.textOf(
            row.getLong("order_number"), row.getObject("received_at", OffsetDateTime.class));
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

  /**
   * 確定用の番号が重なっている受注の 1 件です。番号の値は持ちません。
   *
   * @param group 組の番号。1 から
   * @param members 同じ組の件数
   */
  record Duplicate(
      int group, int members, long orderNumber, OffsetDateTime receivedAt, String status) {

    /** 注文番号と受付日時を、日本時間で並べた文です。 */
    String text() {
      return textOf(orderNumber, receivedAt);
    }

    static String textOf(long orderNumber, OffsetDateTime receivedAt) {
      return "注文番号 %05d 受付 %s"
          .formatted(orderNumber, RECEIVED.format(receivedAt.atZoneSameInstant(JAPAN)));
    }

    String statusLabel() {
      return "ACCEPTED".equals(status) ? "受注済" : "取消";
    }
  }
}
