package bouquet.purchasing.calculation;

/**
 * 発注と入荷の、仮の値の置き場所（1 か所）。
 *
 * <p>3 つとも、要件にない設計者の仮置きで、事業責任者に確かめるまでの値である（rules.md の「未決の問い」）。確かめた結果は、ここだけを直す。 数の上限は、Java
 * の確かめだけで守り、表の制約には入れない。例外は発注番号の桁で、番号の並びの前提なので、変えるときは新しい表の変更で形の制約も直す。
 */
public final class PurchaseLimits {
  /** 必要な本数、発注する本数、入荷した本数の上限（BR21.9）。 */
  public static final int MAX_QUANTITY = 100_000;

  /** 発注番号の頭の文字（BR21.6）。 */
  public static final String NUMBER_PREFIX = "P";

  /** 発注番号の連番の桁（BR21.6）。 */
  public static final int NUMBER_DIGITS = 6;

  /** 発注番号の連番の最大。P999999（BR21.6）。 */
  public static final int MAX_NUMBER = 999_999;

  /** 入荷予定日を、今日から何日先まで受け付けるか（BR21.4、BR25.1）。 */
  public static final int ARRIVAL_DAYS = 90;

  /** 送信ごとの番号の長さの上限（BR21.10）。 */
  public static final int MAX_KEY_LENGTH = 100;

  private PurchaseLimits() {}
}
