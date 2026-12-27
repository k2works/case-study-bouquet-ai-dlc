package bouquet.privacy;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * 戻す途中の印の読み書き（ledger/restore-marker.json。BR48.2）。一時のファイルに書いて名前を替える。
 *
 * <p>読めない印は、安全の側（restoring）として扱うため、読めないことを {@link Reading#unreadable()} で返す。
 */
@Component
class RestoreMarkerStore {
  private static final Pattern RESTORE_ID = Pattern.compile("[0-9a-f]{32}");

  /** 読んだ結果。印がなければ marker も unreadable も偽。 */
  record Reading(Optional<RestoreMarker> marker, boolean unreadable) {}

  private final LedgerFiles files;

  RestoreMarkerStore(LedgerFiles files) {
    this.files = files;
  }

  private java.nio.file.Path file() {
    return files.root().resolve("restore-marker.json");
  }

  void write(RestoreMarker marker) {
    files.ensureDirectories();
    var values = FlatJson.ordered();
    values.put("v", 1);
    values.put("stage", marker.stage());
    values.put("restoreId", marker.restoreId());
    values.put("orderNumberFloor", marker.orderNumberFloor());
    values.put("safetyCopyName", marker.safetyCopyName());
    values.put("backupName", marker.backupName());
    values.put("accepted", marker.accepted());
    values.put("ledgerMissingAccepted", marker.ledgerMissingAccepted());
    values.put("startedAt", marker.startedAt().toString());
    files.atomicReplace(file(), FlatJson.write(values));
  }

  Reading read() {
    Optional<LedgerFiles.Text> text;
    try {
      text = files.read(file());
    } catch (LedgerWriteException e) {
      return new Reading(Optional.empty(), true);
    }
    if (text.isEmpty()) {
      return new Reading(Optional.empty(), false);
    }
    var parsed = FlatJson.read(String.join("\n", text.get().lines()));
    if (parsed.isEmpty()) {
      return new Reading(Optional.empty(), true);
    }
    var values = parsed.get();
    try {
      var stage = values.get("stage");
      var restoreId = values.get("restoreId");
      if (!"1".equals(values.get("v"))
          || (!RestoreMarker.RESTORING.equals(stage) && !RestoreMarker.REDOING.equals(stage))
          || restoreId == null
          || !RESTORE_ID.matcher(restoreId).matches()) {
        return new Reading(Optional.empty(), true);
      }
      var marker =
          new RestoreMarker(
              stage,
              restoreId,
              Long.parseLong(values.getOrDefault("orderNumberFloor", "0")),
              values.get("safetyCopyName"),
              values.getOrDefault("backupName", ""),
              values.getOrDefault("accepted", ""),
              Boolean.parseBoolean(values.get("ledgerMissingAccepted")),
              Instant.parse(values.get("startedAt")));
      return new Reading(Optional.of(marker), false);
    } catch (NumberFormatException | DateTimeParseException | NullPointerException e) {
      return new Reading(Optional.empty(), true);
    }
  }

  /** 印を消す。呼び元は privacy だけ（休止を終える手順の中）。なければ何もしない。 */
  void clear() {
    files.delete(file());
  }
}
