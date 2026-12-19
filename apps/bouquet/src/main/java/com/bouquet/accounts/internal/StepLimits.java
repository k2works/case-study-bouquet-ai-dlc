package com.bouquet.accounts.internal;

import java.sql.Statement;
import java.time.Duration;
import java.util.function.LongSupplier;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * ログインと会員登録の、待つ時間の上限です（scalability-design.md）。
 *
 * <p>この 2 つは、1 回の操作で接続を何度か取ります。全体の設定だけでは、待つ時間の合計が 10 秒を超えるので、段ごとの上限を足します。
 */
@Component
class StepLimits {

  private static final int ANSWER_MILLIS = 3_000;
  private static final long LATEST_START_NANOS = Duration.ofSeconds(3).toNanos();

  private final JdbcTemplate jdbc;
  private final LongSupplier nanoTime;

  @Autowired
  StepLimits(DataSource dataSource) {
    this(dataSource, System::nanoTime);
  }

  StepLimits(DataSource dataSource, LongSupplier nanoTime) {
    this.jdbc = new JdbcTemplate(dataSource);
    this.nanoTime = nanoTime;
  }

  /**
   * 今の保存のまとまりだけに、命令の合計 1 秒と、答えを待つ 3 秒の上限を付けます。まとまりの最初に呼びます。
   *
   * <p>1 つ目はまとまりの終わりに、2 つ目は接続を返したときに、元に戻ります。
   */
  void limitThisSave() {
    jdbc.execute(
        (ConnectionCallback<Void>)
            connection -> {
              connection.setNetworkTimeout(Runnable::run, ANSWER_MILLIS);
              try (Statement statement = connection.createStatement()) {
                statement.execute("set local transaction_timeout = '1s'");
              }
              return null;
            });
  }

  /** 時間を計り始めます。 */
  Watch start() {
    return new Watch(nanoTime);
  }

  /** 始めてからの時間です。 */
  static final class Watch {

    private final LongSupplier nanoTime;
    private final long startedAt;

    private Watch(LongSupplier nanoTime) {
      this.nanoTime = nanoTime;
      this.startedAt = nanoTime.getAsLong();
    }

    /** 始めから 3 秒を超えていたら、保存に進まずに故障とします。 */
    void requireTimeToSave() {
      if (isLate()) {
        throw new IllegalStateException("保存に進む前に、時間の上限を超えました");
      }
    }

    /** 始めから 3 秒を超えていたら、掃除は次の回に任せます。 */
    boolean hasTimeToClean() {
      return !isLate();
    }

    private boolean isLate() {
      return nanoTime.getAsLong() - startedAt > LATEST_START_NANOS;
    }
  }
}
