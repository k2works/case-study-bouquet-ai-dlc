package com.example.bouquet.ordering.application;

import java.util.List;

/**
 * getInputRules の答え（CT4）。時刻にもデータにも左右されない。
 *
 * @param fields 欄ごとの決まり。CT4 の欄の順
 * @param phone 電話番号の決まり
 */
public record InputRuleSet(List<FieldRule> fields, PhoneRule phone) {

  /** 欄の並びを、変えられない形で持つ。 */
  public InputRuleSet {
    fields = List.copyOf(fields);
  }
}
