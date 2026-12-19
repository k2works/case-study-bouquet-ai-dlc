package com.example.bouquet.bootstrap;

import com.zaxxer.hikari.HikariDataSource;
import java.nio.file.Path;

/** 業務のデータを置く、H2 のファイル。アプリの中から開く形だけを使う（SD7）。 */
public final class DatabaseFile {

  /** つなぎが空くのを待つ時間。 */
  private static final long WAIT_MILLIS = 3_000;

  private static final int CONNECTIONS = 10;

  private DatabaseFile() {}

  /** データと記録の置き場所の中の、H2 のファイルの場所（拡張子を除く）。 */
  static Path location(Path varDir) {
    return varDir.toAbsolutePath().normalize().resolve("data").resolve("bouquet");
  }

  /**
   * つなぎ方。保存が終わったと答える前にファイルへ渡し（RD4）、H2 が自分で先に閉じる動きを止め、同じ行を待つ時間を 3 秒にする。
   *
   * <p>H2 が自分で書く記録には保存した値が入ることがあるので、止める（OD2）。
   */
  private static String url(Path varDir) {
    return "jdbc:h2:file:"
        + location(varDir)
        + ";WRITE_DELAY=0;DB_CLOSE_ON_EXIT=FALSE;LOCK_TIMEOUT="
        + WAIT_MILLIS
        + ";TRACE_LEVEL_FILE=0;TRACE_LEVEL_SYSTEM_OUT=0";
  }

  /** 使い回すつなぎを用意する。この時点ではファイルを開かない。 */
  public static HikariDataSource dataSource(Path varDir) {
    HikariDataSource dataSource = new HikariDataSource();
    dataSource.setJdbcUrl(url(varDir));
    dataSource.setUsername("sa");
    dataSource.setPassword("");
    dataSource.setMaximumPoolSize(CONNECTIONS);
    dataSource.setConnectionTimeout(WAIT_MILLIS);
    return dataSource;
  }
}
