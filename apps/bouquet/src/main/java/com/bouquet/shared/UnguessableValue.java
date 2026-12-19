package com.bouquet.shared;

import java.security.SecureRandom;
import java.util.Base64;

/** 推測できない値を作ります。ログインの番号と、確定用の番号に使います（NFR4.4、BR4.3）。 */
public final class UnguessableValue {

  private static final int BYTES = 32;
  private static final SecureRandom RANDOM = new SecureRandom();

  private UnguessableValue() {}

  /** 乱数 32 バイトを、アドレスや Cookie に使える文字にして返します。 */
  public static String next() {
    byte[] bytes = new byte[BYTES];
    RANDOM.nextBytes(bytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }
}
