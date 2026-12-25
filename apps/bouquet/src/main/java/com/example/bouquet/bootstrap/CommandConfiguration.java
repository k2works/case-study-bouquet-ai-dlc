package com.example.bouquet.bootstrap;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;

/**
 * 管理用のコマンドで使うものだけの組み立て。画面と入り口は入れない。アプリの組み立てに混ざらないように、印を付けない。
 *
 * <p>パスワードの再設定と利用の停止は、スタッフの書き換えとログイン中の状態の削除を 1 つのひとまとまりで行うので、作り直しのコマンドと同じく、保存のひとまとまりの仕組みを入れる（RD48）。
 */
@Import(CommonConfiguration.class)
@EnableTransactionManagement
@ComponentScan("com.example.bouquet.staffaccess")
class CommandConfiguration {

  @Bean
  DataSourceTransactionManager transactionManager(HikariDataSource dataSource) {
    return new DataSourceTransactionManager(dataSource);
  }
}
