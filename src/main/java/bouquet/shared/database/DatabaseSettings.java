package bouquet.shared.database;

/** 保存場所へのつなぎ方。パスワードは文字にしても出さない。 */
public record DatabaseSettings(String url, String username, String password) {
  /** 表の形を変える使い手。 */
  public static final String OWNER = "bouquet_owner";

  /** ふだん使う使い手。 */
  public static final String APP = "bouquet_app";

  @Override
  public String toString() {
    return "DatabaseSettings[username=" + username + "]";
  }
}
