package com.bouquet.shared;

/**
 * 入力の長さと大きさの上限です（security-requirements.md の上限の表）。
 *
 * <p>表の定義（db/migration の SQL）にも同じ値があります。変えるときは、新しい番号の SQL も足します。
 */
public final class Limits {

  /** 氏名、単品名、花束の名前、仕入先。 */
  public static final int NAME_LENGTH = 100;

  public static final int ADDRESS_LENGTH = 200;
  public static final int EMAIL_LENGTH = 254;
  public static final int PHONE_LENGTH = 20;
  public static final int PASSWORD_MIN_LENGTH = 12;
  public static final int PASSWORD_MAX_LENGTH = 128;

  /** お届けメッセージ（BR17.2）。表の定義の上限は U1 の 1,000 のままです。 */
  public static final int MESSAGE_LENGTH = 200;

  /** 注文の届け日を選べる、今日から数えた最後の日（BR17.1）。 */
  public static final int DELIVERY_DAYS = 90;

  /** 確定用の番号を使える時間（BR18.1）。 */
  public static final int SUBMISSION_KEY_HOURS = 24;

  /** 品質維持日数とリードタイム。 */
  public static final int DAYS = 365;

  /** 購入単位と数量。 */
  public static final int QUANTITY = 9_999;

  public static final int PRICE = 9_999_999;

  /** 花束 1 つの単品の行。 */
  public static final int COMPOSITION_ROWS = 50;

  /** 1 つの単品の、入荷日ごとの在庫の行（BR24.1）。 */
  public static final int STOCK_LOT_ROWS = 50;

  /** 1 つの単品の、画面に出す入荷予定の件（BR25.1）。 */
  public static final int EXPECTED_ARRIVALS = 50;

  private Limits() {}
}
