package com.example.bouquet;

import java.security.SecureRandom;

/** 試験のたびに乱数で作るパスワード。決まった値をコードに置かない。 */
public final class TestPasswords {

  private static final String LETTERS =
      "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";

  private static final SecureRandom RANDOM = new SecureRandom();

  private TestPasswords() {}

  /** 決めた文字数のパスワードを作る。 */
  public static String random(int length) {
    StringBuilder password = new StringBuilder();
    for (int i = 0; i < length; i++) {
      password.append(LETTERS.charAt(RANDOM.nextInt(LETTERS.length())));
    }
    return password.toString();
  }
}
