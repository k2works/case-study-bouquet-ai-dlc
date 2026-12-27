package bouquet.privacy;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/** 1 日 1 回の処理の最後の記録（ledger/daily-run.json。1 件を上書き。BR50.1）。控えの外にある。 */
@Component
class DailyRunStore {
  /**
   * 1 回の処理の記録。
   *
   * @param finishedAt 終えた時刻。まだ動いている、または止まったときは null
   * @param outcome running、ok、failed のどれか
   */
  record DailyRunRecord(
      Instant startedAt,
      @Nullable Instant finishedAt,
      String outcome,
      int erasedOrders,
      int erasedEntries) {}

  private final LedgerFiles files;

  DailyRunStore(LedgerFiles files) {
    this.files = files;
  }

  private java.nio.file.Path file() {
    return files.root().resolve("daily-run.json");
  }

  void write(DailyRunRecord record) {
    files.ensureDirectories();
    var values = FlatJson.ordered();
    values.put("v", 1);
    values.put("startedAt", record.startedAt().toString());
    values.put("finishedAt", record.finishedAt() == null ? null : record.finishedAt().toString());
    values.put("outcome", record.outcome());
    values.put("erasedOrders", record.erasedOrders());
    values.put("erasedEntries", record.erasedEntries());
    files.atomicReplace(file(), FlatJson.write(values));
  }

  /** 最後の記録。ない、または読めなければ空。 */
  Optional<DailyRunRecord> read() {
    try {
      var text = files.read(file());
      if (text.isEmpty()) {
        return Optional.empty();
      }
      var parsed = FlatJson.read(String.join("\n", text.get().lines()));
      if (parsed.isEmpty() || !"1".equals(parsed.get().get("v"))) {
        return Optional.empty();
      }
      var values = parsed.get();
      var finished = values.get("finishedAt");
      return Optional.of(
          new DailyRunRecord(
              Instant.parse(values.get("startedAt")),
              finished == null ? null : Instant.parse(finished),
              values.getOrDefault("outcome", "failed"),
              Integer.parseInt(values.getOrDefault("erasedOrders", "0")),
              Integer.parseInt(values.getOrDefault("erasedEntries", "0"))));
    } catch (LedgerWriteException
        | DateTimeParseException
        | NumberFormatException
        | NullPointerException e) {
      return Optional.empty();
    }
  }
}
