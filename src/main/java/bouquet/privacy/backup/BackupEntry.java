package bouquet.privacy.backup;

import java.time.Instant;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/**
 * 残っている控え 1 つ。
 *
 * @param name 控えの名前
 * @param kind 種類。一覧のない古い控えは unknown
 * @param createdOn 作った日（日本時間）
 * @param createdAt 作った時刻
 * @param manifest 一覧。ない古い控えは null
 * @param sizeBytes 大きさ
 */
public record BackupEntry(
    String name,
    String kind,
    LocalDate createdOn,
    Instant createdAt,
    @Nullable BackupManifest manifest,
    long sizeBytes) {
  /** 一覧のない古い控えか。戻せるが、件数の確かめを省いて警告する。 */
  public boolean legacy() {
    return manifest == null;
  }
}
