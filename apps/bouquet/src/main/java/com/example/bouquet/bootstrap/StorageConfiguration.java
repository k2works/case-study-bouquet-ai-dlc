package com.example.bouquet.bootstrap;

import com.example.bouquet.shared.JapanClock;
import com.example.bouquet.shared.MonotonicClock;
import com.example.bouquet.shared.operationlog.OperationLog;
import com.zaxxer.hikari.HikariDataSource;
import java.nio.file.Path;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

/** 保存先へのつなぎ、時計、記録。表の形は確かめない。 */
@Configuration
class StorageConfiguration {

  @Bean
  HikariDataSource dataSource(@Value("${bouquet.var-dir}") Path varDir) {
    return DatabaseFile.dataSource(varDir);
  }

  @Bean
  JdbcClient jdbcClient(HikariDataSource dataSource) {
    return JdbcClient.create(dataSource);
  }

  @Bean
  JapanClock japanClock() {
    return new JapanClock(Clock.systemUTC());
  }

  /** かかった時間を測る単調な時刻。確定と受け付けの部品は、時計を直に読まずにこれを使う（OD10、RD64）。 */
  @Bean
  MonotonicClock monotonicClock() {
    return new MonotonicClock(System::nanoTime);
  }

  @Bean
  OperationLog operationLog() {
    return new OperationLog();
  }
}
