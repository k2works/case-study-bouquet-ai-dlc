package com.example.bouquet.staffui;

/** スタッフ用の画面のアドレス。 */
public final class StaffAddresses {

  /** スタッフ用の画面のアドレスの始まり。 */
  public static final String PREFIX = "/staff";

  /** S1 ログイン。 */
  public static final String LOGIN = PREFIX + "/login";

  /** S1 に、30 分の時間切れの文を付けて移る先（BR34.2）。 */
  public static final String LOGIN_EXPIRED = LOGIN + "?reason=expired";

  /** 「続けて使う」。入り口を通るので、ログイン中の状態が延びる（SD38）。 */
  static final String SESSION = PREFIX + "/session";

  /** 延ばさない確かめ（SD37）。入り口を通さないので、ログイン中の状態は延びない。 */
  public static final String SESSION_EXPIRY = SESSION + "/expiry";

  /** ログアウトの操作。 */
  static final String LOGOUT = PREFIX + "/logout";

  /** S2 受注一覧。 */
  static final String ORDERS = PREFIX + "/orders";

  /** S2 の「この受注を取り消す」。取り消せるかを確かめ、確認の窓を開く（W50）。 */
  static final String ORDERS_CANCEL_CHECK = ORDERS + "/cancel-check";

  /** S2 の確認の窓の「はい、取り消す」（W51）。 */
  static final String ORDERS_CANCEL = ORDERS + "/cancel";

  /** S7 電話の注文の入力。開くたびに、新しい注文として印を作る（BR39.2）。 */
  static final String PHONE_ORDERS_NEW = PREFIX + "/phone-orders/new";

  /** S7 の「内容を確認する」。 */
  static final String PHONE_ORDERS_CHECK = PREFIX + "/phone-orders/check";

  /** S7 の確認の画面の「入力に戻って直す」と「届け日を選び直す」。 */
  static final String PHONE_ORDERS_EDIT = PREFIX + "/phone-orders/edit";

  /** S7 の確認の画面の「この内容で受け付ける」。 */
  static final String PHONE_ORDERS_PLACE = PREFIX + "/phone-orders/place";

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

  /** S5 の「この花材を消す」。消せるかだけを確かめる（BR21.3）。 */
  static final String MATERIALS_REMOVE_CHECK = MATERIALS + "/remove-check";

  /** S5 の確認の窓の「はい、消す」。 */
  static final String MATERIALS_REMOVE = MATERIALS + "/remove";

  /** S6 花束。 */
  static final String BOUQUETS = PREFIX + "/bouquets";

  /** S6 の「この花束を消す」。消せるかだけを確かめる（BR21.3）。 */
  static final String BOUQUETS_REMOVE_CHECK = BOUQUETS + "/remove-check";

  /** S6 の確認の窓の「はい、消す」。 */
  static final String BOUQUETS_REMOVE = BOUQUETS + "/remove";

  /** 写真を預ける。入り口は、ここだけ送れる量を広げる（SD17）。 */
  public static final String PHOTO_UPLOAD = BOUQUETS + "/photos";

  /** 預かった写真。預けたログイン中の状態にだけ返す（BR20.8）。 */
  static final String PENDING_PHOTO = PHOTO_UPLOAD + "/{pendingId}";

  /** 登録済みの写真。「出さない」の花束の写真も返す（BR20.8）。 */
  static final String BOUQUET_PHOTO = BOUQUETS + "/{bouquetId}/photo";

  private StaffAddresses() {}
}
