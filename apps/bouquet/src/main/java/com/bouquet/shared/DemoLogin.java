package com.bouquet.shared;

import java.security.SecureRandom;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * デモ起動（プロファイル demo）のときだけ使う、架空のスタッフのログインの値です。
 *
 * <p>パスワードはソースに書かず、起動のたびに作ります。ログイン画面に入れておくために、この値を読みます。
 */
@Component
@Profile("demo")
public class DemoLogin {

  private static final String EMAIL = "demo@example.com";
  private static final String LETTERS = "abcdefghijkmnpqrstuvwxyz23456789";
  private static final int LENGTH = 16;

  private final String password;

  /** パスワードを新しく作ります。 */
  public DemoLogin() {
    SecureRandom random = new SecureRandom();
    StringBuilder made = new StringBuilder();
    for (int i = 0; i < LENGTH; i++) {
      made.append(LETTERS.charAt(random.nextInt(LETTERS.length())));
    }
    this.password = made.toString();
  }

  /** 架空のスタッフのメールアドレスです。 */
  public String email() {
    return EMAIL;
  }

  /** 今回の起動で作ったパスワードです。 */
  public String password() {
    return password;
  }

  @Override
  public String toString() {
    return "DemoLogin[***]";
  }
}
