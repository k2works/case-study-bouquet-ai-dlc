package com.example.bouquet.bootstrap;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 画面のアプリを止めるときに、データのファイルを詰める（SC10）。
 *
 * <p>Spring は止めるとき、Web
 * の受け付けを止めて処理中の要求を終わらせてから、部品を片付ける。詰める部品は保存先のつなぎを使うので、つなぎより先に片付けられる。処理中の保存は、詰める前に終わっている。
 */
@Configuration
class CompactionConfiguration {

  @Bean(destroyMethod = "compact")
  DatabaseCompaction databaseCompaction(HikariDataSource dataSource) {
    return new DatabaseCompaction(dataSource);
  }
}
