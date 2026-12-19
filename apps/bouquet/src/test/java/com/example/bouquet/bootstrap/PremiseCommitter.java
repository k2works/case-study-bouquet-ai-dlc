package com.example.bouquet.bootstrap;

import com.zaxxer.hikari.HikariDataSource;
import java.nio.file.Path;
import org.springframework.jdbc.core.simple.JdbcClient;

/** 強制で終わらせる試験の相手。保存が終わるたびに、その番号を 1 行で知らせる。 */
final class PremiseCommitter {

  private PremiseCommitter() {}

  public static void main(String[] args) {
    try (HikariDataSource dataSource = DatabaseFile.dataSource(Path.of(args[0]))) {
      JdbcClient client = JdbcClient.create(dataSource);
      client.sql("CREATE TABLE premise_commit (number INT)").update();
      for (int number = 1; number <= 100_000; number++) {
        client.sql("INSERT INTO premise_commit VALUES (:number)").param("number", number).update();
        System.out.println("committed " + number);
      }
    }
  }
}
