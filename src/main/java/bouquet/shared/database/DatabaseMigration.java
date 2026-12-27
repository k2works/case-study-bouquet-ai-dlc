package bouquet.shared.database;

import bouquet.shared.StartupException;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.jspecify.annotations.Nullable;

/**
 * 表の変更。順番の付いたファイル（db/migration）で行う。
 *
 * <p>控えを読む使い手（bouquet_backup）のパスワードは、移行のたびに afterMigrate.sql が置き換える。値は {@code migrate} を呼ぶ側が環境変数
 * DB_BACKUP_PASSWORD から渡す。残りの数と確かめは、値を使わない。
 */
public class DatabaseMigration {
  /** 控えを読む使い手のパスワードの形。無作為の 24 バイトの 16 進数。 */
  public static final Pattern BACKUP_PASSWORD_SHAPE = Pattern.compile("[0-9a-f]{48}");

  /** 置き換えの値を渡す環境変数の名前。 */
  public static final String BACKUP_PASSWORD_VARIABLE = "DB_BACKUP_PASSWORD";

  /** 表の変更のファイルの場所を替える、システムプロパティの名前。デモ環境の入れ物だけが使う。 */
  public static final String LOCATIONS_PROPERTY = "bouquet.migration.locations";

  private static final String DEFAULT_LOCATIONS = "classpath:db/migration";

  private final @Nullable String backupPassword;
  private final Flyway flyway;

  /** 残りの数と確かめだけに使う。表の変更（migrate）は、値がないため断る。 */
  public DatabaseMigration(DataSource dataSource) {
    this(dataSource, null);
  }

  /** 表の変更に使う。値の形は migrate のときに確かめる。 */
  public DatabaseMigration(DataSource dataSource, @Nullable String backupPassword) {
    this.backupPassword = backupPassword;
    var configuration =
        Flyway.configure()
            .dataSource(dataSource)
            .locations(System.getProperty(LOCATIONS_PROPERTY, DEFAULT_LOCATIONS))
            // 保存場所のほうが新しいことは許す。前の版に戻しても起動できるようにするため（NFR14.2）。
            .ignoreMigrationPatterns("*:future")
            .cleanDisabled(true);
    if (backupPassword != null && BACKUP_PASSWORD_SHAPE.matcher(backupPassword).matches()) {
      configuration.placeholders(Map.of("backupPassword", backupPassword));
    }
    flyway = configuration.load();
  }

  /**
   * まだ済んでいない変更を行う。失敗した変更は元に戻る。
   *
   * @return 行った変更の数
   */
  public int migrate() {
    if (backupPassword == null || backupPassword.isEmpty()) {
      throw new StartupException(BACKUP_PASSWORD_VARIABLE + " がありません。.env に無作為の値を足してください。");
    }
    if (!BACKUP_PASSWORD_SHAPE.matcher(backupPassword).matches()) {
      throw new StartupException(BACKUP_PASSWORD_VARIABLE + " の形が正しくありません（小文字の 16 進数 48 文字）。");
    }
    try {
      return flyway.migrate().migrationsExecuted;
    } catch (FlywayException e) {
      // 失敗の文は、実行した SQL を含むことがある。値を含む文は、そのまま残さない。
      var cause = new IllegalStateException(redact(e.getMessage()));
      cause.setStackTrace(e.getStackTrace());
      throw new StartupException("表の変更に失敗しました。途中の変更は元に戻しました。", cause);
    }
  }

  private String redact(@Nullable String message) {
    if (message == null || backupPassword == null) {
      return "";
    }
    return message.replace(backupPassword, "***");
  }

  /** コードにある、いちばん新しい変更の番号。 */
  public int latestVersion() {
    var all = flyway.info().all();
    var latest = 0;
    for (var info : all) {
      if (info.getVersion() != null) {
        latest = Math.max(latest, Integer.parseInt(info.getVersion().getVersion()));
      }
    }
    return latest;
  }

  /** まだ済んでいない変更の数。 */
  public int countPending() {
    return flyway.info().pending().length;
  }

  /** コードにある変更が、すべて済んでいることを確かめる。 */
  public void verify() {
    var result = flyway.validateWithResult();
    if (!result.validationSuccessful) {
      var scripts =
          result.invalidMigrations.stream()
              .map(migration -> migration.version + " " + migration.description)
              .collect(Collectors.joining("、"));
      throw new StartupException(
          "表の形が、この版と合いません（" + scripts + "）。./bouquet setup か ./bouquet upgrade で、表の変更を済ませてください。");
    }
  }
}
