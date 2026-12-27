package bouquet.privacy;

import bouquet.operationlog.OperationLog;
import bouquet.ordering.Ordering;
import bouquet.shared.Actor;
import bouquet.shared.Result;
import bouquet.shared.database.Transactions;
import java.sql.SQLException;
import java.time.Duration;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * 期限の消去（BR45.2、BR45.3）。期限が過ぎた受注の個人情報と、その操作の記録の個人情報を、区切りごとに 1 つの取引で消す。
 *
 * <p>確定した区切りは残り、失敗した区切りだけが前と同じになる。次の処理が続きをやり直す。何度行っても同じ。件数だけを結果と出来事に残し、 注文番号を 1 件ごとに出さない。
 * 押さえる順は、受注の注文番号の順（U5 から U7 と同じ）。
 */
@Component
class Retention {
  private static final Logger LOG = LoggerFactory.getLogger(Retention.class);

  /** 1 区切りの受注の件数（NFR1.50。測って決める。250、500、1,000 の順に試す）。 */
  static final int CHUNK_SIZE = 500;

  /** 区切りの取引の中で、行の押さえと文を待つ時間。 */
  static final Duration LOCK_TIMEOUT = Duration.ofSeconds(3);

  static final Duration STATEMENT_TIMEOUT = Duration.ofSeconds(5);

  /** 行の押さえを待ちきれなかった区切りを、やり直す回数（取引の単位）。 */
  static final int ATTEMPTS = 3;

  private record Chunk(int orders, int entries, @Nullable String next) {}

  private final Ordering ordering;
  private final OperationLog operationLog;
  private final Transactions transactions;
  private final JdbcClient jdbc;

  Retention(
      Ordering ordering, OperationLog operationLog, Transactions transactions, JdbcClient jdbc) {
    this.ordering = ordering;
    this.operationLog = operationLog;
    this.transactions = transactions;
    this.jdbc = jdbc;
  }

  /**
   * 期限が過ぎたものを、すべて消す。
   *
   * @param today 今日（日本時間）。取引の外で 1 度だけ決めて渡す
   */
  RetentionCounts run(LocalDate today) {
    var orders = 0;
    var entries = 0;
    var chunks = 0;
    String after = null;
    do {
      var chunk = runChunk(today, after);
      orders += chunk.orders();
      entries += chunk.entries();
      chunks += chunk.orders() > 0 ? 1 : 0;
      after = chunk.next();
      LOG.atInfo()
          .addKeyValue("event", "retention.chunk-completed")
          .addKeyValue("chunkNo", chunks)
          .addKeyValue("orderCount", chunk.orders())
          .addKeyValue("entryCount", chunk.entries())
          .addKeyValue("hasNext", after != null)
          .log("期限が過ぎた個人情報の 1 区切りを消しました。");
    } while (after != null);
    LOG.atInfo()
        .addKeyValue("event", "privacy.retention-completed")
        .addKeyValue("orders", orders)
        .addKeyValue("entries", entries)
        .addKeyValue("chunks", chunks)
        .log("期限が過ぎた個人情報を消しました。");
    return new RetentionCounts(orders, entries, chunks);
  }

  /** 1 区切り。行の押さえを待ちきれなかったときだけ、取引ごとやり直す。 */
  private Chunk runChunk(LocalDate today, @Nullable String after) {
    for (var attempt = 1; ; attempt++) {
      try {
        return transactions
            .runInOneTransaction(
                Actor.system("retention"),
                () -> {
                  jdbc.sql("SET LOCAL lock_timeout = '" + LOCK_TIMEOUT.toMillis() + "ms'").update();
                  jdbc.sql("SET LOCAL statement_timeout = '" + STATEMENT_TIMEOUT.toMillis() + "ms'")
                      .update();
                  var erased = ordering.anonymizeExpiredOrders(today, CHUNK_SIZE, after);
                  var entries = operationLog.anonymizeEntries(erased.orderNumbers(), null);
                  return Result.done(
                      new Chunk(erased.orderNumbers().size(), entries, erased.next()));
                })
            .value();
      } catch (DataAccessException e) {
        if (attempt >= ATTEMPTS || !isWaitFailure(e)) {
          throw e;
        }
        LOG.atWarn()
            .addKeyValue("event", "privacy.retention-chunk-retry")
            .addKeyValue("attempt", attempt)
            .log("区切りを待ちきれなかったため、やり直します。");
      }
    }
  }

  /** 行の押さえの時間切れ（55P03）か、行き詰まり（40P01）。 */
  private static boolean isWaitFailure(Throwable failure) {
    for (var cause = failure; cause != null; cause = cause.getCause()) {
      if (cause instanceof SQLException sql
          && ("55P03".equals(sql.getSQLState()) || "40P01".equals(sql.getSQLState()))) {
        return true;
      }
    }
    return false;
  }
}
