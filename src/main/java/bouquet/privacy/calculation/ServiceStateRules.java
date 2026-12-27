package bouquet.privacy.calculation;

/**
 * 起動のときの、休止の旗の決め方（BR48.2）。印のファイルを先に見て、次に表を見る。ファイルも表も知らない。
 *
 * <p>印が読めないときは、restoring の印があるものとして扱う（安全の側）。
 */
public final class ServiceStateRules {
  /** 控えから戻す作業の印の状態。 */
  public enum Marker {
    NONE,
    /** 戻している途中。 */
    RESTORING,
    /** 受けた求めを消し直している途中。 */
    REDOING,
    /** 読めない、壊れている。 */
    UNREADABLE
  }

  /** 表の休止の状態。 */
  public enum Table {
    NOT_SUSPENDED,
    SUSPENDED,
    UNREADABLE
  }

  /** 画面が持つ、休止の旗。 */
  public enum Flag {
    NONE,
    RESTORING,
    REDOING,
    /** 表は休止だが、印がない。休止のままにして警告する。 */
    MARKER_MISSING
  }

  /**
   * 決めた結果。
   *
   * @param flag 立てる旗
   * @param suspendInTable 表を休止に書き換えるか
   * @param startRedo 消し直しを始めるか
   * @param warnMarkerMissing 印がないことを警告するか
   */
  public record Start(
      Flag flag, boolean suspendInTable, boolean startRedo, boolean warnMarkerMissing) {
    /** 休止の旗が立っているか。 */
    public boolean isSuspended() {
      return flag != Flag.NONE;
    }
  }

  private ServiceStateRules() {}

  public static Start decide(Marker marker, Table table) {
    return switch (marker) {
      case RESTORING, UNREADABLE -> new Start(Flag.RESTORING, false, false, false);
      case REDOING -> new Start(Flag.REDOING, table != Table.SUSPENDED, true, false);
      case NONE ->
          table == Table.SUSPENDED
              ? new Start(Flag.MARKER_MISSING, false, false, true)
              : new Start(Flag.NONE, false, false, false);
    };
  }
}
