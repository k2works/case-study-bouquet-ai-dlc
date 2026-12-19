package com.bouquet.accounts.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bouquet.testing.DatabaseTest;
import java.sql.Connection;
import java.time.Duration;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import javax.sql.DataSource;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.transaction.support.TransactionTemplate;

/** ログインと会員登録の、待つ時間の上限を確かめます（NFR1.11、scalability-design.md）。 */
@Tag("u2")
class StepLimitsTest extends DatabaseTest {

  private static final int USUAL_NETWORK_TIMEOUT = 6_000;

  @Autowired private StepLimits limits;
  @Autowired private DataSource dataSource;
  @Autowired private TransactionTemplate transaction;

  @Test
  void 付けた保存のまとまりでは_命令の合計が_1_秒_答えを待つのが_3_秒までになる() {
    transaction.executeWithoutResult(status -> {
      limits.limitThisSave();

      assertThat(transactionTimeout()).isEqualTo("1s");
      assertThat(networkTimeout()).isEqualTo(3_000);
    });
  }

  @Test
  void 終わった後の接続には_上限が残らない() {
    Set<Integer> used = new HashSet<>();
    transaction.executeWithoutResult(status -> {
      limits.limitThisSave();
      used.add(backend());
    });

    boolean sameConnectionSeen = false;
    for (int i = 0; i < 20 && !sameConnectionSeen; i++) {
      sameConnectionSeen =
          transaction.execute(status -> {
            assertThat(transactionTimeout()).isEqualTo("0");
            assertThat(networkTimeout()).isEqualTo(USUAL_NETWORK_TIMEOUT);
            return used.contains(backend());
          });
    }
    assertThat(sameConnectionSeen).as("同じ接続をもう一度使って確かめた").isTrue();
  }

  @Test
  void 合計が_1_秒を超えると_途中で打ち切られ_何も残らない() {
    assertThatThrownBy(() ->
            transaction.executeWithoutResult(status -> {
              limits.limitThisSave();
              jdbc.update(
                  """
                  insert into accounts.login_session
                    (session_id, account_kind, account_id, last_activity_at)
                  values (repeat('a', 64), 'CUSTOMER', 1, '2026-12-21T10:00:00+09:00')
                  """);
              jdbc.execute("select pg_sleep(4)");
            }))
        .isInstanceOf(RuntimeException.class);

    assertThat(countOf("accounts.login_session")).isZero();
  }

  @Test
  void 始めから_3_秒を超えたら_保存に進まず_掃除もしない() {
    AtomicLong nanos = new AtomicLong(1_000);
    StepLimits.Watch watch = new StepLimits(dataSource, nanos::get).start();

    nanos.addAndGet(Duration.ofSeconds(3).toNanos());
    assertThatCode(watch::requireTimeToSave).doesNotThrowAnyException();
    assertThat(watch.hasTimeToClean()).isTrue();

    nanos.incrementAndGet();
    assertThatThrownBy(watch::requireTimeToSave).isInstanceOf(IllegalStateException.class);
    assertThat(watch.hasTimeToClean()).isFalse();
  }

  private String transactionTimeout() throws DataAccessException {
    return jdbc.queryForObject("select current_setting('transaction_timeout')", String.class);
  }

  private int networkTimeout() {
    return jdbc.execute((ConnectionCallback<Integer>) Connection::getNetworkTimeout);
  }

  private int backend() {
    return jdbc.queryForObject("select pg_backend_pid()", Integer.class);
  }
}
