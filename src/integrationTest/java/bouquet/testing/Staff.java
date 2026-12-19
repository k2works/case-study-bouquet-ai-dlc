package bouquet.testing;

import bouquet.accounts.Accounts;
import bouquet.shared.Actor;

/** 画面を動かすテストの担当者。 */
public final class Staff {
  /** 最初の管理者の ID。 */
  public static final String SATO = "sato";

  /** テストの中だけで使うパスワード。 */
  public static final String PASSWORD = "春の 花束を つくる花屋です";

  private Staff() {}

  /** 最初の管理者を作り、仮のパスワードを返す。 */
  public static String createSato(TestApp app) {
    return app.get(Accounts.class)
        .createFirstAdmin(Actor.system("create-admin"), SATO, "佐藤")
        .value()
        .password()
        .reveal();
  }

  /** 最初の管理者を作り、PASSWORD に決めておく。 */
  public static void createSatoWithPassword(TestApp app) {
    var accounts = app.get(Accounts.class);
    createSato(app);
    accounts.changePassword(Actor.staff(SATO, true), new bouquet.shared.Secret(PASSWORD)).value();
  }
}
