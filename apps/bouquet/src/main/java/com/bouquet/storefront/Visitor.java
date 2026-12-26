package com.bouquet.storefront;

/**
 * 画面の上に出す、見ている人です。
 *
 * @param customerName ログインしている得意先の氏名。ログインしていないか、分からなければ null
 * @param known ログインしているかどうかが分かっているか。故障の直後は確かめないので、false になる
 */
public record Visitor(String customerName, boolean known) {

  static final Visitor UNKNOWN = new Visitor(null, false);
  static final Visitor NOT_LOGGED_IN = new Visitor(null, true);

  static Visitor customer(String name) {
    return new Visitor(name, true);
  }

  public boolean isCustomer() {
    return customerName != null;
  }
}
