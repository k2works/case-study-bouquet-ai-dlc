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

  /** この PC で動かした命令。 */
  public static Actor system(String commandName) {
    return new Actor(Kind.SYSTEM, commandName, false);
  }

  public boolean isStaff() {
    return kind == Kind.STAFF;
  }
}
