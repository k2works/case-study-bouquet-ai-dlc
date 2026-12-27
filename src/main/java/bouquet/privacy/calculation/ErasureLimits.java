package bouquet.privacy.calculation;

/** 消す求めの上限。仮の値は、ここ 1 か所だけが持つ（決めるのは事業責任者。測って決め直す）。 */
public final class ErasureLimits {
  /** 1 人の得意先の受注の件数の上限。超えた得意先は、画面からも手元の命令からも消せない。 */
  public static final int MAX_ORDERS = 1_000;

  private ErasureLimits() {}
}
