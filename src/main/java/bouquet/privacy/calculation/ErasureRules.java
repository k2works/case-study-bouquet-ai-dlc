package bouquet.privacy.calculation;

import java.util.regex.Pattern;

/** 求めの形と、受注の件数の上限の確かめ（BR46.2、BR46.5）。保存を知らない。 */
public final class ErasureRules {
  private static final Pattern RANDOM_ID = Pattern.compile("[0-9a-f]{32}");

  /** 確かめの結果。 */
  public enum Check {
    /** 受け付ける。 */
    ACCEPTED,
    /** 得意先の番号や件数の形が正しくない。 */
    MALFORMED,
    /** 受注が上限を超える（too-many-orders）。 */
    TOO_MANY_ORDERS
  }

  private ErasureRules() {}

  /** 得意先の番号と受注の件数から、求めを受け付けられるかを調べる。 */
  public static Check check(String customerId, int orderCount) {
    if (!isRequestId(customerId) || orderCount < 0) {
      return Check.MALFORMED;
    }
    return orderCount > ErasureLimits.MAX_ORDERS ? Check.TOO_MANY_ORDERS : Check.ACCEPTED;
  }

  /** 無作為の長い番号（32 桁の 16 進数）の形か。得意先の番号と求めの番号が同じ形。 */
  public static boolean isRequestId(String value) {
    return value != null && RANDOM_ID.matcher(value).matches();
  }
}
