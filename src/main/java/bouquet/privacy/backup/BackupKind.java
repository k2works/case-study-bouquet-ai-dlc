package bouquet.privacy.backup;

import java.util.Optional;

/** 控えの種類。4 つとも同じ形で作る。違いは使い手と一覧の kind だけ（NFR9.22）。 */
public enum BackupKind {
  DAILY("daily", false),
  MANUAL("manual", false),
  UPGRADE("upgrade", true),
  BEFORE_RESTORE("before-restore", true);

  private final String wire;
  private final boolean usesOwner;

  BackupKind(String wire, boolean usesOwner) {
    this.wire = wire;
    this.usesOwner = usesOwner;
  }

  /** 一覧に書く名前。 */
  public String wire() {
    return wire;
  }

  /** 表の持ち主の資格で取る種類か。false なら bouquet_backup。 */
  public boolean usesOwner() {
    return usesOwner;
  }

  public static Optional<BackupKind> fromWire(String text) {
    for (var kind : values()) {
      if (kind.wire.equals(text)) {
        return Optional.of(kind);
      }
    }
    return Optional.empty();
  }
}
