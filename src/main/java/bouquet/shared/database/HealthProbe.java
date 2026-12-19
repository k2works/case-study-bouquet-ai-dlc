package bouquet.shared.database;

import com.zaxxer.hikari.HikariDataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;

/** 保存場所に書けて、読めるかの確かめ（NFR10.3）。確かめ専用の 1 本と 1 行だけを使う。 */
public class HealthProbe implements AutoCloseable {
  private static final Logger LOG = LoggerFactory.getLogger(HealthProbe.class);

  private final HikariDataSource pool;
  private final JdbcClient jdbc;

  HealthProbe(HikariDataSource pool) {
    this.pool = pool;
    jdbc = JdbcClient.create(pool);
  }

  /** 使えなければ「いいえ」。失敗したときだけ記録する。 */
  public boolean isReady() {
    try {
      return jdbc.sql(
              """
              /* health.probe */
              UPDATE health_probe SET checked_at = now() WHERE id = 1 RETURNING true
              """)
          .query(Boolean.class)
          .single();
    } catch (DataAccessException e) {
      LOG.atError().addKeyValue("event", "health.failed").setCause(e).log("保存場所を使えませんでした。");
      return false;
    }
  }

  @Override
  public void close() {
    pool.close();
  }
}
