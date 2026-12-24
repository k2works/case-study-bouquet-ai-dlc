package bouquet.ordering.calculation;

/**
 * 受注の範囲と上限（BR30.1、BR31.3、BR31.4）。仮の値は、ここだけが持つ。
 *
 * <p>どれも、仮の値である。変えるときはここだけを直す。
 */
public final class OrderLimits {
  /** 届け日にできる、最も早い日（今日から数えた日数）。 */
  public static final int DELIVERY_MIN_DAYS = 2;

  /** 届け日にできる、最も遅い日（今日から数えた日数）。 */
  public static final int DELIVERY_MAX_DAYS = 90;

  /** 注文番号の最大。連番はこれを超えない。 */
  public static final int ORDER_NUMBER_MAX = 999_999;

  /** 注文番号の警告の境目。これを超えたら、警告を出す。 */
  public static final int ORDER_NUMBER_WARNING = 899_999;

  /** 近い日の案内に示す日の数。 */
  public static final int NEAREST_COUNT = 3;

  /** 1 ページの件数。 */
  public static final int HISTORY_PAGE_SIZE = 20;

  private OrderLimits() {}
}
