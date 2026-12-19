package com.example.bouquet.storefrontui;

import java.util.List;

/** 得意先の画面のアドレス。どれもログインなしで開ける。 */
public final class StorefrontAddresses {

  /** C1 商品一覧。 */
  static final String BOUQUETS = "/";

  /** C2 注文の入力。 */
  static final String ORDER = "/order";

  /** 内容の確認に進む操作。返事で C3 を示す。 */
  static final String CONFIRM = ORDER + "/confirm";

  /** 注文の確定の操作。返事で C4 を示す。 */
  static final String PLACE = ORDER + "/place";

  /** 得意先の画面のアドレスのすべて。 */
  public static final List<String> ALL = List.of(BOUQUETS, ORDER, CONFIRM, PLACE);

  private StorefrontAddresses() {}
}
