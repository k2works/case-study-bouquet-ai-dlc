package com.example.bouquet.bootstrap;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;

/**
 * 作り直しのコマンドで使うものだけの組み立て。アプリの組み立てに混ざらないように、印を付けない。
 *
 * <p>形の違うデータも作り直せるように、表の形は確かめない。架空のデータは、アプリと同じ操作を、アプリと同じ 1
 * 件ずつのひとまとまりで呼んで入れる（RD24）。行を押さえる操作は、ひとまとまりの中でしか動かないためである。表を消して作る命令と形の番号の読み書きは、ひとまとまりの外で行い、途中で止まったことは形の番号で分かる（RD6）。
 */
@Import(StorageConfiguration.class)
@EnableTransactionManagement
@ComponentScan({
  "com.example.bouquet.productcatalog",
  "com.example.bouquet.inventory",
  "com.example.bouquet.ordering"
})
class ResetConfiguration {

  @Bean
  DataSourceTransactionManager transactionManager(HikariDataSource dataSource) {
    return new DataSourceTransactionManager(dataSource);
  }
}
