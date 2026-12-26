package com.bouquet.testing;

import com.bouquet.BouquetApplication;
import java.util.Map;
import java.util.UUID;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** 指定したデータベースにつないで、テストのほかのアプリとは別に動かすアプリです。閉じると止まります。 */
public final class RunningShop implements AutoCloseable {

  private final ConfigurableApplicationContext context;

  /** アプリを動かします。動かすたびに、プログラムの中に残る状態は空から始まります。 */
  public RunningShop(PostgreSQLContainer database) {
    Map<String, Object> settings = TestPostgres.settingsFor(database);
    this.context =
        new SpringApplicationBuilder(BouquetApplication.class, TestAccounts.class, TestShop.class)
            .profiles("test")
            .properties(settings)
            // 同じ JVM で動かすほかのアプリと、管理の名前がぶつからないようにします
            .properties("spring.jmx.enabled=false", "instance=" + UUID.randomUUID())
            .run();
  }

  public int port() {
    return ((WebServerApplicationContext) context).getWebServer().getPort();
  }

  public <T> T bean(Class<T> type) {
    return context.getBean(type);
  }

  @Override
  public void close() {
    context.close();
  }
}
