package bouquet.privacy.backup;

/** 控えの作成の結果。 */
public sealed interface BackupResult {
  /** 作れた。 */
  record Created(BackupManifest manifest) implements BackupResult {}

  /** 同じ日の daily があるため、作らなかった。 */
  record Skipped(String reason) implements BackupResult {}

  /**
   * 作れなかった。reason は no-space、db-unreachable、unreadable、timeout、manifest-failed、dump-failed、no-lock。
   */
  record Failed(String reason) implements BackupResult {}
}
