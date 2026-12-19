package com.bouquet.web;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** 得意先向けの画面に出す、店の連絡先です。決まるまでは、例だと分かる値を設定に書いておきます。 */
@Component("shopContact")
public class ShopContact {

  private final String phone;
  private final String hours;

  ShopContact(
      @Value("${bouquet.shop.phone}") String phone, @Value("${bouquet.shop.hours}") String hours) {
    this.phone = phone;
    this.hours = hours;
  }

  /** 電話番号です。 */
  public String getPhone() {
    return phone;
  }

  /** 受付時間です。 */
  public String getHours() {
    return hours;
  }
}
