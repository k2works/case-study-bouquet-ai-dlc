package bouquet.catalog;

import bouquet.shared.logging.OperationNumber;
import java.io.IOException;
import java.nio.file.DirectoryIteratorException;
import java.time.Clock;
import java.time.Duration;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.TransactionException;

/**
 * 使わなくなった写真の片付け（F22、BR9.5）。
 *
 * <p>中身、情報の順に消す。途中で止まっても情報が残るため、次の回に続きから消せる。日数は仕組みの時計で数え、確認用の日付は使わない。
 */
@Component
class PhotoCleanup {
  private static final Logger LOG = LoggerFactory.getLogger(PhotoCleanup.class);

  /** 30 日分の控えから前の時点に戻しても、中身が欠けないようにする。 */
  private static final Duration KEPT = Duration.ofDays(31);

  private final PhotoStore store;
  private final PhotoDirectory directory;
  private final Clock clock;

  PhotoCleanup(PhotoStore store, PhotoDirectory directory, Clock clock) {
    this.store = store;
    this.directory = directory;
    this.clock = clock;
  }

  /** 片付けを 1 回行う。失敗しても例外にせず、記録に残して次の回に任せる。 */
  void run() {
    try (var _ = MDC.putCloseable(OperationNumber.KEY, OperationNumber.create())) {
      var started = System.nanoTime();
      var round = new Round();
      try {
        var limit = clock.instant().minus(KEPT);
        round.deleteDetached(store.readDetachedUntil(limit));
        round.deleteWithoutInformation(directory.findWrittenUntil(limit));
      } catch (IOException
          | DirectoryIteratorException
          | DataAccessException
          | TransactionException e) {
        // 写真の情報か置き場所を読めない。情報のないものを見分けられないため、ここでやめる。
        round.failure = e;
      }
      round.log(Duration.ofNanos(System.nanoTime() - started));
    }
  }

  /** 1 回の片付けと、その結果。 */
  private final class Round {
    private int deleted;
    private int failed;
    private @Nullable Exception failure;

    private void deleteDetached(Collection<String> photoIds) {
      photoIds.forEach(this::delete);
    }

    private void deleteWithoutInformation(Set<String> written) {
      var unknown = new HashSet<>(written);
      store.readExisting(written).forEach(unknown::remove);
      unknown.forEach(this::delete);
    }

    private void delete(String photoId) {
      try {
        directory.delete(photoId);
        store.deleteDetached(photoId);
        deleted++;
      } catch (IOException | DataAccessException | TransactionException e) {
        failed++;
        failure = e;
      }
    }

    private void log(Duration time) {
      var line = failure == null ? LOG.atInfo() : LOG.atWarn().setCause(failure);
      line.addKeyValue("event", "photo.cleanup-finished")
          .addKeyValue("deletedCount", deleted)
          .addKeyValue("failedCount", failed)
          .addKeyValue("durationMillis", time.toMillis())
          .log("使わなくなった写真を片付けました。");
    }
  }
}
