package com.example.bouquet.storefrontui;

import com.example.bouquet.ordering.application.FieldRule;
import com.example.bouquet.ordering.application.PhoneRule;
import java.util.stream.Collectors;

/**
 * C2 の 1 つの欄に書き出す、決まりと誤りの文の属性（BR28.1、SD26）。値はどれも、Ordering の決まりと StorefrontUI の文の表から作り、入力の値を含まない。
 * 属性を付けないものは null にする。
 *
 * @param required 必須か（data-rule-required）
 * @param maxLength 見た目の文字数の上限（data-rule-max-length）
 * @param maxCodePoints 符号の数の上限（data-rule-max-code-points）
 * @param format 形の名前（data-rule-format）
 * @param multiline LF を受け付けるか（data-rule-multiline）
 * @param digits 電話番号の数字の数。空白で区切る（data-rule-digits）
 * @param messageRequired 空のときの文（data-message-required）
 * @param messageTooLong 長すぎるときの文（data-message-too-long）
 * @param messageBadFormat 形が違うときの文（data-message-bad-format）
 */
record ScreenRule(
    String required,
    String maxLength,
    String maxCodePoints,
    String format,
    String multiline,
    String digits,
    String messageRequired,
    String messageTooLong,
    String messageBadFormat) {

  private static final String PHONE = "phone";

  /** Ordering の決まりと、欄の文から作る。文は、その種類の誤りが起こりうる欄にだけ付ける。 */
  static ScreenRule of(FieldRule rule, PhoneRule phone, EntryField field) {
    boolean isPhone = PHONE.equals(rule.format());
    boolean canBeTooLong = rule.maxLength().isPresent() && !isPhone;
    return new ScreenRule(
        String.valueOf(rule.required()),
        rule.maxLength().isPresent() ? String.valueOf(rule.maxLength().getAsInt()) : null,
        rule.maxCodePoints().isPresent() ? String.valueOf(rule.maxCodePoints().getAsInt()) : null,
        rule.format(),
        String.valueOf(rule.multiline()),
        isPhone
            ? phone.digits().stream().map(String::valueOf).collect(Collectors.joining(" "))
            : null,
        rule.required() ? field.required() : null,
        canBeTooLong ? field.tooLong() : null,
        rule.maxLength().isPresent() ? field.badFormat() : null);
  }
}
