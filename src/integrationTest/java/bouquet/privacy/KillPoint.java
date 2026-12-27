package bouquet.privacy;

/**
 * 手順の決めた点（P1 から P6）で、処理を途中で捨てる（強制終了の代わり。テストの側だけ）。
 *
 * <p>Error を投げるので、手順の中の「失敗を受けて続ける」道は通らず、その点で処理が消えたのと同じになる。
 */
final class KillPoint extends ErasureProbe {
  /** 処理を捨てた印。 */
  static final class KillError extends Error {
    private static final long serialVersionUID = 1L;

    KillError(Point point) {
      super("処理を捨てた: " + point);
    }
  }

  private final Point at;

  KillPoint(Point at) {
    this.at = at;
  }

  @Override
  void reached(Point point) {
    if (point == at) {
      throw new KillError(point);
    }
  }
}
