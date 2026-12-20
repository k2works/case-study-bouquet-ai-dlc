package com.example.bouquet.staffui;

/** スタッフ用の画面のアドレス。 */
public final class StaffAddresses {

  /** スタッフ用の画面のアドレスの始まり。 */
  public static final String PREFIX = "/staff";

  /** S1 ログイン。 */
  public static final String LOGIN = PREFIX + "/login";

  /** ログアウトの操作。 */
  static final String LOGOUT = PREFIX + "/logout";

  /** S2 受注一覧。 */
  static final String ORDERS = PREFIX + "/orders";

  /** S3 在庫推移。 */
  static final String PROJECTION = PREFIX + "/projection";

  /** S4 在庫と入荷予定。現在の在庫の保存も、ここに送る。 */
  static final String STOCK = PREFIX + "/stock";

  /** S4 の「現在の在庫」の枠を、今の内容に戻す。 */
  static final String STOCK_RESET = STOCK + "/reset";

  /** S4 の入荷予定の保存。 */
  static final String ARRIVALS = STOCK + "/arrivals";

  /** S4 の「入荷予定」の枠を、今の内容に戻す。 */
  static final String ARRIVALS_RESET = ARRIVALS + "/reset";

  /** S4 の「入荷した」。届いた花材を在庫に移す。 */
  static final String RECEIVE = ARRIVALS + "/receive";

  /** S5 花材。 */
  static final String MATERIALS = PREFIX + "/materials";

  /** S6 花束。 */
  static final String BOUQUETS = PREFIX + "/bouquets";

  private StaffAddresses() {}
}
