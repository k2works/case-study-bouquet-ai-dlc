package bouquet.privacy;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * 戻す途中の印（ledger/restore-marker.json）。控えの外にある。
 *
 * @param stage restoring（戻している途中）か redoing（受けた求めを消し直している途中）
 * @param restoreId 無作為の 32 桁の 16 進数。二重の記録を防ぐ
 * @param orderNumberFloor 戻した後、注文番号の連番が少なくともこの数まで進む
 * @param safetyCopyName 戻す前の写しの名前。省いたときは null
 * @param backupName 戻した控えの名前
 * @param accepted 認めた指定の名前（コンマ区切り）。なければ空
 * @param ledgerMissingAccepted 求めの記録がないまま戻すことを認めた
 */
record RestoreMarker(
    String stage,
    String restoreId,
    long orderNumberFloor,
    @Nullable String safetyCopyName,
    String backupName,
    String accepted,
    boolean ledgerMissingAccepted,
    Instant startedAt) {
  static final String RESTORING = "restoring";
  static final String REDOING = "redoing";

  RestoreMarker withStage(String newStage) {
    return new RestoreMarker(
        newStage,
        restoreId,
        orderNumberFloor,
        safetyCopyName,
        backupName,
        accepted,
        ledgerMissingAccepted,
        startedAt);
  }
}
