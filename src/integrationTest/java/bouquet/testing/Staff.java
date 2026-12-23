package bouquet.testing;

import bouquet.accounts.Accounts;
import bouquet.accounts.StaffMembers;
import bouquet.shared.Actor;
import bouquet.shared.Secret;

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
    createSato(app);
    decidePassword(app, SATO, true);
  }

  /** 佐藤が担当者を登録し、PASSWORD に決めておく。 */
  public static void createWithPassword(TestApp app, String staffId, String name, boolean isAdmin) {
    app.get(StaffMembers.class).register(Actor.staff(SATO, true), staffId, name, isAdmin).value();
    decidePassword(app, staffId, isAdmin);
  }

  private static void decidePassword(TestApp app, String staffId, boolean isAdmin) {
    app.get(Accounts.class)
        .changePassword(Actor.staff(staffId, isAdmin), new Secret(PASSWORD))
        .value();
  }
}
