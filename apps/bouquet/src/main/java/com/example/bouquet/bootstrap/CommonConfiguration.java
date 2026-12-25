package com.example.bouquet.bootstrap;

import com.zaxxer.hikari.HikariDataSource;
import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

/** アプリとスタッフの登録の両方で使うもの。使い始める前に、前の形のファイルを移し替え、表の形を確かめる。 */
@Configuration
@Import(StorageConfiguration.class)
public class CommonConfiguration {

  @Bean
  DatabaseSchema databaseSchema(
      JdbcClient client, HikariDataSource dataSource, @Value("${bouquet.var-dir}") Path varDir) {
    // 移し替えは 1 本だけのつなぎで行うので、使い回すつなぎがファイルを開く前でなければならない（RD29）
    if (dataSource.getHikariPoolMXBean() != null) {
      throw new IllegalStateException("つなぎの使い回しが、移し替えの前に始まっています");
    }
    new DatabaseMigration(DatabaseFile.location(varDir), _ -> {}).run();
    DatabaseSchema schema = new DatabaseSchema(client);
    schema.prepare();
    return schema;
  }
}
