package com.bouquet.web;

import java.util.Arrays;
import java.util.List;

/**
 * 使ってよいアドレスの一覧です（NFR5.3）。画面のまとまりごとに 1 つ、Bean として置きます。
 *
 * <p>どの一覧にもないアドレスは、ログインしていてもいなくても「ページが見つかりません」になります。
 */
public record AllowedAddresses(List<Address> addresses) {

  public AllowedAddresses {
    addresses = List.copyOf(addresses);
  }

  /** 「GET /login」のように、送り方とアドレスの型を並べて書きます。 */
  public static AllowedAddresses of(String... addresses) {
    return new AllowedAddresses(Arrays.stream(addresses).map(Address::parse).toList());
  }

  /** 送り方とアドレスの型です。 */
  public record Address(String method, String pattern) {

    private static Address parse(String text) {
      String[] parts = text.split(" ", 2);
      return new Address(parts[0], parts[1]);
    }
  }
}
