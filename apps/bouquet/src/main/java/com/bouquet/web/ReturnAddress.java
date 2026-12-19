package com.bouquet.web;

import java.util.Map;

/**
 * ログインの後に開く画面です（BR10.6）。{@link ReturnAddresses} が、決まった型から作り直したものだけを持ちます。
 *
 * @param address 画面のアドレス。戻り先がなければ空の文字
 * @param numbers アドレスに入れた番号。名前ごとに、数字だけの値を持つ
 */
public record ReturnAddress(String address, Map<String, String> numbers) {

  /** 戻り先がないことを表します。 */
  public static final ReturnAddress NONE = new ReturnAddress("", Map.of());

  public ReturnAddress {
    numbers = Map.copyOf(numbers);
  }

  public boolean isPresent() {
    return !address.isEmpty();
  }

  /** 番号の値です。なければ空の文字です。 */
  public String number(String name) {
    return numbers.getOrDefault(name, "");
  }
}
