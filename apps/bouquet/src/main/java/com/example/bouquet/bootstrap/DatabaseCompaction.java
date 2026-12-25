package com.example.bouquet.bootstrap;

import com.zaxxer.hikari.HikariDataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import org.springframework.dao.DataAccessResourceFailureException;

/**
 * データのファイルを詰める（SC10）。
 *
 * <p>H2 は、写真を取り替えても古い写真の場所をすぐには詰めない。{@code SHUTDOWN COMPACT}
 * で詰めると、開いていたつなぎはすべて切れるので、使い回すつなぎを捨てさせる。次に使うときは、ファイルを開き直す。
 */
final class DatabaseCompaction {

  private final HikariDataSource dataSource;

  DatabaseCompaction(HikariDataSource dataSource) {
    this.dataSource = dataSource;
  }

  /** ファイルを詰めて閉じる。つなぎを一度も使っていなければ、詰めるものはないので、何もしない。 */
  void compact() {
    if (dataSource.isClosed() || dataSource.getHikariPoolMXBean() == null) {
      return;
    }
    try {
      Connection connection = dataSource.getConnection();
      try {
        Statement statement = connection.createStatement();
        statement.execute("SHUTDOWN COMPACT");
      } finally {
        // 詰めたあとのつなぎは切れていて、ふつうには返せないので、捨てる
        dataSource.evictConnection(connection);
      }
    } catch (SQLException failure) {
      throw new DataAccessResourceFailureException("データのファイルを詰められませんでした", failure);
    } finally {
      dataSource.getHikariPoolMXBean().softEvictConnections();
    }
  }
}
