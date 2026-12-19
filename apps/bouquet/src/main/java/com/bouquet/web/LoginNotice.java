package com.bouquet.web;

import java.util.Arrays;

/** アドレスの notice で伝える知らせです。決まった 2 つの値だけを受け付けます（security-design.md）。 */
public enum LoginNotice {
  /** 期限が切れたので、ログインの画面へ移した（BR10.6）。 */
  EXPIRED("expired", "時間がたったため、もう一度ログインしてください。"),
  /** ログアウトした（BR11.1）。 */
  LOGGED_OUT("logged-out", "ログアウトしました。");

  /** アドレスに付ける値の名前です。 */
  public static final String PARAMETER = "notice";

  private final String value;
  private final String text;

  LoginNotice(String value, String text) {
    this.value = value;
    this.text = text;
  }

  public String value() {
    return value;
  }

  /** 送られた値に合う文章です。決まった値でなければ null です。 */
  public static String textOf(String sent) {
    return Arrays.stream(values())
        .filter(notice -> notice.value.equals(sent))
        .map(notice -> notice.text)
        .findFirst()
        .orElse(null);
  }
}
