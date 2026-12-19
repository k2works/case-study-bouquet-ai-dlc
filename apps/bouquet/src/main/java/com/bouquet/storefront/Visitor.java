package com.bouquet.storefront;

import com.bouquet.web.SessionWatch;

/**
 * 画面の上に出す、見ている人です。
 *
 * @param customerName ログインしている得意先の氏名。ログインしていないか、分からなければ null
 * @param known ログインしているかどうかが分かっているか。故障の直後は確かめないので、false になる
 * @param watch ログインの期限を知らせるための値。ログインしている得意先でなければ null
 */
public record Visitor(String customerName, boolean known, SessionWatch watch) {

  static final Visitor UNKNOWN = new Visitor(null, false, null);
  static final Visitor NOT_LOGGED_IN = new Visitor(null, true, null);

  static Visitor customer(String name, SessionWatch watch) {
    return new Visitor(name, true, watch);
  }

  public boolean isCustomer() {
    return customerName != null;
  }
}
