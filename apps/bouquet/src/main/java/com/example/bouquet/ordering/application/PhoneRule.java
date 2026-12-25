package com.example.bouquet.ordering.application;

import java.util.List;

/**
 * 電話番号の決まり（CT4 の phone の決まり）。
 *
 * @param digits 受け付ける数字の数
 * @param maxLength ハイフンを含めた全体の長さの上限。超えれば badFormat
 */
public record PhoneRule(List<Integer> digits, int maxLength) {

  /** 数字の数の並びを、変えられない形で持つ。 */
  public PhoneRule {
    digits = List.copyOf(digits);
  }
}
