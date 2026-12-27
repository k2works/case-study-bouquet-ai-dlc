package bouquet.shared.database;

import bouquet.shared.StartupException;
import java.time.Duration;
import java.util.ArrayList;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 保存場所の設定。
 *
 * @param user 動かす役目が使う使い手
 * @param login 使い手の名前を決められない置き場所（デモ環境の借り物の保存場所）のための名前。空なら、役目で決まる名前を使う
 * @param appPassword DB_APP_PASSWORD
 * @param ownerPassword DB_OWNER_PASSWORD
 * @param startupWait 起動のとき、つながるまで待つ時間
 * @param checkSchema 起動のとき、表の版を確かめるか。表を変える命令だけが外す
 */
@ConfigurationProperties("bouquet.database")
public record DatabaseProperties(
    String url,
    User user,
    String login,
    String appPassword,
    String ownerPassword,
    Duration startupWait,
    boolean checkSchema) {

  /** 保存場所の使い手。 */
  public enum User {
    APP,
    OWNER
  }

  /** つなぎ方を作る。足りない設定は、名前だけを示して起動をやめる。 */
  public DatabaseSettings settings() {
    var isOwner = user == User.OWNER;
    var password = isOwner ? ownerPassword : appPassword;
    var missing = new ArrayList<String>();
    if (url.isBlank()) {
      missing.add("DB_URL");
    }
    if (password.isBlank()) {
      missing.add(isOwner ? "DB_OWNER_PASSWORD" : "DB_APP_PASSWORD");
    }
    if (!missing.isEmpty()) {
      throw new StartupException("起動の設定が足りません: " + String.join("、", missing));
    }
    var username =
        !login.isBlank() ? login : isOwner ? DatabaseSettings.OWNER : DatabaseSettings.APP;
    return new DatabaseSettings(url, username, password);
  }

  @Override
  public String toString() {
    return "DatabaseProperties[user=" + user + "]";
  }
}
