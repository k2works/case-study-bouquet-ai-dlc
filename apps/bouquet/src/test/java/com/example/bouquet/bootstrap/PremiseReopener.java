package com.example.bouquet.bootstrap;

import com.zaxxer.hikari.HikariDataSource;
import java.io.IOException;
import java.nio.file.Path;
import org.springframework.jdbc.core.simple.JdbcClient;

/** 開き直す試験の相手。前の保存を読み、次の番号を 1 件だけ保存して知らせ、止められるのを待つ。 */
final class PremiseReopener {

  private PremiseReopener() {}

  public static void main(String[] args) throws IOException {
    try (HikariDataSource dataSource = DatabaseFile.dataSource(Path.of(args[0]))) {
      // 古い内容を残す時間（ふだんは 45 秒）を 0 にして、長く使ったファイルと同じ状態をすぐに作る
      dataSource.setJdbcUrl(dataSource.getJdbcUrl() + ";RETENTION_TIME=0");
      JdbcClient client = JdbcClient.create(dataSource);
      client.sql("CREATE TABLE IF NOT EXISTS premise_commit (number INT)").update();
      int found =
          client
              .sql("SELECT COALESCE(MAX(number), 0) FROM premise_commit")
              .query(Integer.class)
              .single();
      System.out.println("found " + found);
      client.sql("INSERT INTO premise_commit VALUES (:number)").param("number", found + 1).update();
      System.out.println("committed");
      // 試験が先に終わると入力が閉じるので、このプログラムも残らない
      while (System.in.read() >= 0) {
        Thread.onSpinWait();
      }
    }
  }
}
