package com.bouquet.shared;

/** スタッフの役割です（契約 C0）。 */
public enum Role {
  FLORIST("フローリスト"),
  PURCHASER("仕入スタッフ"),
  ORDER_CLERK("受注スタッフ");

  private final String label;

  Role(String label) {
    this.label = label;
  }

  /** 画面や文書で使う名前です。 */
  public String label() {
    return label;
  }
}
