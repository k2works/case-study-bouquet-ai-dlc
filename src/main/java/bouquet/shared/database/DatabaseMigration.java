package bouquet.shared.database;

import bouquet.shared.StartupException;
import java.util.stream.Collectors;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;

/** 表の変更。順番の付いたファイル（db/migration）で行う。 */
public class DatabaseMigration {
  private final Flyway flyway;

  public DatabaseMigration(DataSource dataSource) {
    flyway =
        Flyway.configure()
            .dataSource(dataSource)
            .locations("classpath:db/migration")
            // 保存場所のほうが新しいことは許す。前の版に戻しても起動できるようにするため（NFR14.2）。
            .ignoreMigrationPatterns("*:future")
            .cleanDisabled(true)
            .load();
  }

  /**
   * まだ済んでいない変更を行う。失敗した変更は元に戻る。
   *
   * @return 行った変更の数
   */
  public int migrate() {
    try {
      return flyway.migrate().migrationsExecuted;
    } catch (FlywayException e) {
      throw new StartupException("表の変更に失敗しました。途中の変更は元に戻しました。", e);
    }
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
