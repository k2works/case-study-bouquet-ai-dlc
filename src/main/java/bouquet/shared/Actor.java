package bouquet.shared;

/** 操作する人（K1）。画面の部品が確かめてから、業務の部品に渡す。 */
public record Actor(Kind kind, String id, boolean isAdmin) {

  /** 操作する人の種類。 */
  public enum Kind {
    STAFF,
    CUSTOMER,
    SYSTEM
  }

  public static Actor staff(String staffId, boolean isAdmin) {
    return new Actor(Kind.STAFF, staffId, isAdmin);
  }

  /** ログインの状態から決まった得意先（K1。U5 が足した）。管理者ではない。 */
  public static Actor customer(String customerId) {
    return new Actor(Kind.CUSTOMER, customerId, false);
  }

  /** この PC で動かした命令。 */
  public static Actor system(String commandName) {
    return new Actor(Kind.SYSTEM, commandName, false);
  }

  public boolean isStaff() {
    return kind == Kind.STAFF;
  }
}
