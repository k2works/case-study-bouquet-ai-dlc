package bouquet.shared.database;

import com.zaxxer.hikari.HikariDataSource;
import java.time.Duration;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

/** 保存場所の部品。つながり、表の版が合うことを確かめてから、ほかの部品に渡す。 */
@Configuration
@EnableConfigurationProperties(DatabaseProperties.class)
class DatabaseConfiguration {
  private static final Logger LOG = LoggerFactory.getLogger(DatabaseConfiguration.class);
  private static final Duration SLOW_QUERY = Duration.ofSeconds(1);

  @Bean
  HikariDataSource connectionPool(
      DatabaseProperties properties,
      @org.springframework.beans.factory.annotation.Value("${bouquet.database.pool:}")
          String kind) {
    var settings = properties.settings();
    var pool =
        switch (kind) {
          case "command" -> ConnectionPools.command(settings);
          case "migration" -> ConnectionPools.migration(settings);
          case "main" -> ConnectionPools.main(settings);
          default ->
              properties.checkSchema()
                  ? ConnectionPools.main(settings)
                  : ConnectionPools.migration(settings);
        };
    try {
      DatabaseStartup.waitUntilReady(pool, properties.startupWait());
      if (properties.checkSchema()) {
        new DatabaseMigration(pool).verify();
      }
      return pool;
    } catch (RuntimeException e) {
      pool.close();
      throw e;
    }
  }

  /** ほかの部品が使うつなぎ。 */
  @Bean
  @Primary
  DataSource dataSource(HikariDataSource connectionPool) {
    return new ObservedDataSource(connectionPool, DatabaseConfiguration::warnSlowQuery);
  }

  @Bean
  HealthProbe healthProbe(DatabaseProperties properties) {
    return new HealthProbe(ConnectionPools.healthCheck(properties.settings()));
  }

  private static void warnSlowQuery(String name, Duration time) {
    if (time.compareTo(SLOW_QUERY) > 0) {
      LOG.atWarn()
          .addKeyValue("event", "query.slow")
          .addKeyValue("query", name)
          .addKeyValue("durationMillis", time.toMillis())
          .log("問い合わせに時間がかかりました。");
    }
  }
}
