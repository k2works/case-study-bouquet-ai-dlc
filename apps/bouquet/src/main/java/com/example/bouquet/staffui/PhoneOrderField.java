package com.example.bouquet.staffui;

import java.util.List;

/**
 * S7 の 1 つの入力の欄と、その欄の誤りの文（BR38.1）。文は、U4 の rules の「欄ごとの誤りの文」の表と同じにする。StaffUI は StorefrontUI
 * に頼れないので、同じ表を持つ（機能の設計の Q1）。同じであることは、S7 と C2 の欄の属性を比べる試験が確かめる。文のない種類は null。
 *
 * @param field 業務の欄の名前（CT4）
 * @param id 画面の欄の id と、送る名前
 * @param required 空のときの文
 * @param tooLong 長すぎるときの文
 * @param badFormat 形が違うときの文
 */
record PhoneOrderField(String field, String id, String required, String tooLong, String badFormat) {

  private static final String PHONE_FORM = "は、半角の数字とハイフンで、10 桁か 11 桁の番号を入力してください（例：000-0000-0000）";

  /** 欄の表。CT4 の欄の順で、画面の上からの順と同じ。 */
  static final List<PhoneOrderField> ALL =
      List.of(
          new PhoneOrderField("deliveryDate", "deliveryDate", "届け日を選んでください", null, null),
          text("recipient.name", "recipientName", "届け先のお名前", 50),
          text("recipient.address", "recipientAddress", "届け先の住所", 200),
          phone("recipient.phone", "recipientPhone", "届け先の電話番号"),
          new PhoneOrderField(
              "message", "message", null, "お届けメッセージは 200 文字までです", "お届けメッセージに使えない文字が入っています"),
          text("customer.name", "customerName", "ご注文者のお名前", 50),
          phone("customer.phone", "customerPhone", "ご注文者の電話番号"),
          new PhoneOrderField(
              "customer.email",
              "customerEmail",
              null,
              "メールアドレスは 254 文字までです",
              "メールアドレスの形を確かめてください（例：mihon@example.com）"));

  /** 業務の欄の名前から引く。 */
  static PhoneOrderField of(String field) {
    return ALL.stream()
        .filter(entry -> entry.field().equals(field))
        .findFirst()
        .orElseThrow(() -> new IllegalArgumentException("知らない欄"));
  }

  private static PhoneOrderField text(String field, String id, String name, int length) {
    return new PhoneOrderField(
        field, id, name + "を入力してください", name + "は " + length + " 文字までです", name + "に使えない文字が入っています");
  }

  private static PhoneOrderField phone(String field, String id, String name) {
    return new PhoneOrderField(field, id, name + "を入力してください", null, name + PHONE_FORM);
  }
}
