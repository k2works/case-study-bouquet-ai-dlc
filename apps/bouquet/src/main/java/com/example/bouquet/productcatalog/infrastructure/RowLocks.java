package com.example.bouquet.productcatalog.infrastructure;

import java.time.Duration;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Supplier;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** 行を押さえる読み方と、制約の読み替えの、保存先の細部。 */
final class RowLocks {

  /** 待つ時間の刻み。0.1 秒単位に切り上げる（RD23）。 */
  private static final Duration STEP = Duration.ofMillis(100);

  private RowLocks() {}

  /** 行を押さえる句。待つ時間を渡されたときは、その秒数だけ待つ。H2 は小数の秒を受け付ける（Step 2 で確かめた）。 */
  static String forUpdate(Optional<Duration> wait) {
    return wait.map(RowLocks::seconds)
        .map(seconds -> " FOR UPDATE WAIT " + seconds)
        .orElse(" FOR UPDATE");
  }

  /** ひとまとまりの外で押さえようとしたら誤りにする。押さえたまま外に出ないようにするため（RD24）。 */
  static void requireTransaction() {
    if (!TransactionSynchronizationManager.isActualTransactionActive()) {
      throw new IllegalStateException("行を押さえる操作は、ひとまとまりの中で呼びます");
    }
  }

  /**
   * 押さえて読む。待ちきれなければ、{@link CannotAcquireLockException} にする。H2
   * は待ちきれないことを問い合わせの時間切れとして返すので、業務の部品が見分けられる形に読み替える（RD23）。
   */
  static <T> T locking(Supplier<T> read) {
    requireTransaction();
    try {
      return read.get();
    } catch (QueryTimeoutException timeout) {
      throw new CannotAcquireLockException("行を押さえるのを待ちきれませんでした", timeout);
    }
  }

  /** 重なりを断る制約のうち、決めた名前の制約に当たったか。 */
  static boolean violates(DuplicateKeyException duplicate, String constraint) {
    String message = String.valueOf(duplicate.getMostSpecificCause().getMessage());
    return message.toUpperCase(Locale.ROOT).contains(constraint.toUpperCase(Locale.ROOT));
  }

  /** 0.1 秒の数に切り上げ、「秒.十分の一秒」の文字にする。小数の型は使わない。 */
  private static String seconds(Duration wait) {
    long tenths = Math.max(1, Math.ceilDiv(wait.toNanos(), STEP.toNanos()));
    return (tenths / 10) + "." + (tenths % 10);
  }
}
