package com.example.bouquet.shared.operationlog;

import java.util.regex.Pattern;

/** 記録に入れる値の確かめ（SD28、Q5）。届いた文字は書き換えられるので、決まった形に合う値だけを記録に入れる。 */
final class LogValues {

  /** 決まった形に合わない値の代わりに書く文字。 */
  static final String UNREADABLE = "unreadable";

  /** 花束と花材の番号の決まった形。アプリは、いつも UUID の正規の形（小文字の 16 進と 4 つのハイフン）で作る。 */
  private static final Pattern BOUQUET_ID =
      Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");

  /** 受注の経路の決まった形。小文字の英字 1 から 16 文字（web、phone）。 */
  private static final Pattern CHANNEL = Pattern.compile("[a-z]{1,16}");

  /** 受注番号の決まった形。「A-」と 4 桁から 9 桁の数字（SD54）。 */
  private static final Pattern ORDER_NUMBER = Pattern.compile("A-[0-9]{4,9}");

  private LogValues() {}

  /** 決まった形に合う花束の番号はそのまま、合わなければ unreadable を返す。入ってきた文字は、一部も返さない。 */
  static String bouquetId(String sent) {
    return matches(BOUQUET_ID, sent);
  }

  /** 決まった形に合う花材の番号はそのまま、合わなければ unreadable を返す。花材の番号も、花束と同じ UUID の正規の形で作る（OD18）。 */
  static String materialId(String sent) {
    return matches(BOUQUET_ID, sent);
  }

  /** 決まった形に合う受注の経路はそのまま、合わなければ unreadable を返す（OD17、Q2）。 */
  static String channel(String sent) {
    return matches(CHANNEL, sent);
  }

  /** 決まった形に合う受注番号はそのまま、合わなければ unreadable を返す（SD54）。 */
  static String orderNumber(String sent) {
    return matches(ORDER_NUMBER, sent);
  }

  private static String matches(Pattern shape, String sent) {
    return sent != null && shape.matcher(sent).matches() ? sent : UNREADABLE;
  }
}
