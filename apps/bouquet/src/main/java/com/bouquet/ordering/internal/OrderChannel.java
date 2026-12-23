package com.bouquet.ordering.internal;

/** 受注の受付方法です。 */
enum OrderChannel {
  WEB("WEB"),
  /** 電話。電話注文の画面は U8 が作ります。 */
  PHONE("電話");

  private final String label;

  OrderChannel(String label) {
    this.label = label;
  }

  /** 画面に出す名前です。 */
  String label() {
    return label;
  }
}
