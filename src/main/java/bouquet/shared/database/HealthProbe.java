package bouquet.shared.database;

import com.zaxxer.hikari.HikariDataSource;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 保存場所に書けて、読めるかの確かめ（NFR10.3、NFR10.15）。確かめ専用の 1 本と 1 行だけを使う。
 *
 * <p>更新と、発注の表、数え場所の表、得意先の表、受注の表（各 1 行まで）、注文番号の連番（値を読むだけ）の読み取りを 1 つの文にまとめる。 文の時間切れ 1
 * 秒が全体の上限になる。失敗したときだけ、1 つずつ試して、どれが読めなかったかを記録に残す。
 */
public class HealthProbe implements AutoCloseable {
  private static final Logger LOG = LoggerFactory.getLogger(HealthProbe.class);

  private static final String UPDATE = "UPDATE health_probe SET checked_at = now() WHERE id = 1";

  /** 失敗の原因をたどるために、1 つずつ試す読み取り。名前と文。 */
  private static final List<String[]> READS =
      List.of(
          new String[] {"health_probe", UPDATE + " RETURNING true"},
          new String[] {
            "purchase_order",
            "SELECT true FROM (SELECT 1 FROM purchase_order LIMIT 1) AS one"
                + " UNION ALL SELECT true LIMIT 1"
          },
          new String[] {
            "purchase_number_counter",
            "SELECT true FROM (SELECT 1 FROM purchase_number_counter LIMIT 1) AS one"
                + " UNION ALL SELECT true LIMIT 1"
          },
          new String[] {
            "customer",
            "SELECT true FROM (SELECT 1 FROM customer LIMIT 1) AS one"
                + " UNION ALL SELECT true LIMIT 1"
          },
          new String[] {
            "shop_order",
            "SELECT true FROM (SELECT 1 FROM shop_order LIMIT 1) AS one"
                + " UNION ALL SELECT true LIMIT 1"
          },
          // 連番は、値を読むだけで進めない（nextval は呼ばない）。
          new String[] {"order_number_seq", "SELECT last_value IS NOT NULL FROM order_number_seq"},
          new String[] {
            "order_delivery_change",
            "SELECT true FROM (SELECT 1 FROM order_delivery_change LIMIT 1) AS one"
                + " UNION ALL SELECT true LIMIT 1"
          },
          new String[] {
            "service_state",
            "SELECT true FROM (SELECT 1 FROM service_state LIMIT 1) AS one"
                + " UNION ALL SELECT true LIMIT 1"
          });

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
              WITH touched AS (
                UPDATE health_probe SET checked_at = now() WHERE id = 1 RETURNING true AS ok
              ),
              orders AS (SELECT 1 FROM purchase_order LIMIT 1),
              counter AS (SELECT 1 FROM purchase_number_counter LIMIT 1),
              customers AS (SELECT 1 FROM customer LIMIT 1),
              shop_orders AS (SELECT 1 FROM shop_order LIMIT 1),
              sequence AS (SELECT last_value FROM order_number_seq),
              changes AS (SELECT 1 FROM order_delivery_change LIMIT 1),
              states AS (SELECT 1 FROM service_state LIMIT 1)
              SELECT ok FROM touched
                WHERE (SELECT count(*) FROM orders) >= 0
                  AND (SELECT count(*) FROM counter) >= 0
                  AND (SELECT count(*) FROM customers) >= 0
                  AND (SELECT count(*) FROM shop_orders) >= 0
                  AND (SELECT count(*) FROM sequence) >= 0
                  AND (SELECT count(*) FROM changes) >= 0
                  AND (SELECT count(*) FROM states) >= 0
              """)
          .query(Boolean.class)
          .single();
    } catch (DataAccessException e) {
      LOG.atError()
          .addKeyValue("event", "health.failed")
          .addKeyValue("probe", String.join(",", failedReads()))
          .setCause(e)
          .log("保存場所を使えませんでした。");
      return false;
    }
  }

  /** 失敗のあとにだけ、読み取りを 1 つずつ試して、読めなかった名前を返す。つなげないときは空になる。 */
  private List<String> failedReads() {
    var failed = new ArrayList<String>();
    for (var read : READS) {
      try {
        jdbc.sql("/* health.probe-one */ " + read[1]).query(Boolean.class).optional();
      } catch (DataAccessException e) {
        failed.add(read[0]);
      }
    }
    return failed;
  }

  @Override
  public void close() {
    pool.close();
  }
}
