package bouquet.catalog;

import bouquet.operationlog.NewEntry;
import bouquet.operationlog.OperationLog;
import bouquet.shared.Actor;
import bouquet.shared.Conflict;
import bouquet.shared.Refusal;
import bouquet.shared.Result;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** 基本情報の変更に共通する、版の確かめ（BR1.5）と操作の記録（BR1.7）。 */
@Component
class CatalogChanges {
  private final OperationLog operationLog;

  CatalogChanges(OperationLog operationLog) {
    this.operationLog = operationLog;
  }

  /** 今もあり、画面を開いたときの版のままなら、次へ進める。 */
  static <R extends Versioned> Result<R> checkVersion(Optional<R> found, int readVersion) {
    if (found.isEmpty()) {
      return Result.refused(Refusal.NOT_FOUND);
    }
    return found.get().version() == readVersion ? Result.done(found.get()) : conflictWith(found);
  }

  static <T> Result<T> conflictWith(Optional<? extends Versioned> found) {
    var current = found.orElseThrow();
    return Result.refused(
        Refusal.CHANGED_BY_OTHER, new Conflict(current.updatedBy(), current.updatedAt(), current));
  }

  void record(
      Actor actor, String operationKind, String targetKind, String targetId, String content) {
    operationLog.appendEntry(actor, NewEntry.of(operationKind, targetKind, targetId, content));
  }
}
