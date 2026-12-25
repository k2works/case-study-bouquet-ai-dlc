package com.example.bouquet.ordering.application;

import java.util.Arrays;

/** 注文を受け付けた道筋（CT4）。 */
public enum OrderChannel {
  /** 得意先が画面から送った注文。 */
  WEB("web"),

  /** スタッフが電話で聞いて、S7 から受け付けた注文（BR40.1）。 */
  PHONE("phone");

  private final String code;

  OrderChannel(String code) {
    this.code = code;
  }

  /** 保存と記録に書く文字（{@code web}、{@code phone}）。 */
  public String code() {
    return code;
  }

  /** 保存した文字から読む。知らない文字なら、例外にする。 */
  static OrderChannel of(String code) {
    return Arrays.stream(values())
        .filter(channel -> channel.code.equals(code))
        .findFirst()
        .orElseThrow();
  }
}
