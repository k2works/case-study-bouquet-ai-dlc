package com.bouquet.ordering.screen;

/** 届け先です（契約 C4 の recipient）。 */
public record Recipient(String name, String address, String phone) {

  @Override
  public String toString() {
    return "Recipient[***]";
  }
}
