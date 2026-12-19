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

  /** S4 在庫。 */
  static final String STOCK = PREFIX + "/stock";

  /** S5 花材。 */
  static final String MATERIALS = PREFIX + "/materials";

  /** S6 花束。 */
  static final String BOUQUETS = PREFIX + "/bouquets";

  private StaffAddresses() {}
}
