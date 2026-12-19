package com.bouquet.accounts.parts;

/** 注文する本人の連絡先です（契約 C1）。 */
public record CustomerContact(String name, String phone) {

  @Override
  public String toString() {
    return "CustomerContact[***]";
  }
}
