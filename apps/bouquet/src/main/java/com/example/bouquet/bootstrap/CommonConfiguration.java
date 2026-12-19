package com.example.bouquet.bootstrap;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

/** アプリとスタッフの登録の両方で使うもの。使い始める前に、表の形を確かめる。 */
@Configuration
@Import(StorageConfiguration.class)
public class CommonConfiguration {

  @Bean
  DatabaseSchema databaseSchema(JdbcClient client) {
    DatabaseSchema schema = new DatabaseSchema(client);
    schema.prepare();
    return schema;
  }
}
