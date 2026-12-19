package com.bouquet.ordering.screen;

/** 受注の状態です。 */
public enum OrderStatus {
  ACCEPTED("受注済"),
  /** U1 では、この状態にする操作はありません。 */
  CANCELLED("取消");

  private final String label;

  OrderStatus(String label) {
    this.label = label;
  }

  /** 画面に出す名前です。 */
  public String label() {
    return label;
  }
}
