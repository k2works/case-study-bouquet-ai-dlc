package bouquet.demo;

import java.security.SecureRandom;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * デモ起動（プロファイル demo）のときだけ使う、架空の担当者のログインの値。
 *
 * <p>パスワードはソースに書かず、起動のたびに作る。ログインの画面に初めから入れておくために、この値を読む。
 */
@Component
@Profile("demo")
@ConditionalOnWebApplication
public class DemoLogin {
  /** 架空の担当者の ID。 */
  public static final String STAFF_ID = "demo";

  /** 架空の得意先のメールアドレス。 */
  public static final String CUSTOMER_EMAIL = "demo-customer@example.com";

  private static final String LETTERS = "abcdefghijkmnpqrstuvwxyz23456789";
  private static final int LENGTH = 16;

  private final String password;
  private final String customerPassword;

  /** パスワードを新しく作る。 */
  public DemoLogin() {
    var random = new SecureRandom();
    this.password = made(random);
    this.customerPassword = made(random);
  }

  private static String made(SecureRandom random) {
    var made = new StringBuilder();
    for (var i = 0; i < LENGTH; i++) {
      made.append(LETTERS.charAt(random.nextInt(LETTERS.length())));
    }
    return made.toString();
  }

  /** 架空の担当者の ID。ログインの画面に入れる。 */
  public String staffId() {
    return STAFF_ID;
  }

  /** 今回の起動で作ったパスワード。ログインの画面に入れる。 */
  public String password() {
    return password;
  }

  /** 架空の得意先のメールアドレス。お客様向けのログインの画面に入れる。 */
  public String customerEmail() {
    return CUSTOMER_EMAIL;
  }

  /** 架空の得意先の、今回の起動で作ったパスワード。お客様向けのログインの画面に入れる。 */
  public String customerPassword() {
    return customerPassword;
  }

  @Override
  public String toString() {
    return "DemoLogin[***]";
  }
}
