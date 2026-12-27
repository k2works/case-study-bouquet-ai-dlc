package bouquet.testing;

import bouquet.shared.database.DatabaseMigration;
import bouquet.shared.database.DatabaseSettings;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

/**
 * テストのたびに作って捨てる PostgreSQL 18。
 *
 * <p>入れ物は 1 回のテストの実行で 1 つだけ起動し、テストのまとまりごとに別のデータベースを作る。
 */
public final class TestDatabase {
  private static final String OWNER_PASSWORD = randomPassword();
  private static final String APP_PASSWORD = randomPassword();

  /** 控えを取る使い手のパスワード。無作為の 24 バイトを 16 進数 48 文字にしたもの。固定の値は書かない。 */
  public static final String BACKUP_PASSWORD = randomBackupPassword();

  private static final AtomicInteger NUMBER = new AtomicInteger();

  private final PostgreSQLContainer container;
  private final String name;

  private TestDatabase(PostgreSQLContainer container, String name) {
    this.container = container;
    this.name = name;
  }

  /** 表のない、空のデータベースを作る。 */
  public static TestDatabase empty() {
    var container = Holder.CONTAINER;
    var name = "test_" + NUMBER.incrementAndGet();
    JdbcClient.create(
            new DriverManagerDataSource(
                container.getJdbcUrl(), DatabaseSettings.OWNER, OWNER_PASSWORD))
        .sql("CREATE DATABASE " + name)
        .update();
    return new TestDatabase(container, name);
  }

  /** 表を作り終えたデータベースを作る。 */
  public static TestDatabase migrated() {
    var database = empty();
    new DatabaseMigration(database.ownerDataSource(), BACKUP_PASSWORD).migrate();
    return database;
  }

  /** ほかと分けた入れ物を起動する。止めたり戻したりするテストのため。 */
  public static TestDatabase separateContainer() {
    var database = new TestDatabase(start(), "bouquet");
    new DatabaseMigration(database.ownerDataSource(), BACKUP_PASSWORD).migrate();
    return database;
  }

  /** 確定のたびに保存装置へ書く、本番と同じ設定の入れ物を起動する。速さの測定のため。 */
  public static TestDatabase durable() {
    var database = new TestDatabase(start("fsync=on"), "bouquet");
    new DatabaseMigration(database.ownerDataSource(), BACKUP_PASSWORD).migrate();
    return database;
  }

  /** 版を指定して上げる Flyway。afterMigrate.sql の置き換えの値を持つ。古い版の確かめ用。 */
  public static org.flywaydb.core.Flyway flywayTo(DataSource ownerDataSource, String target) {
    return org.flywaydb.core.Flyway.configure()
        .dataSource(ownerDataSource)
        .target(target)
        .placeholders(java.util.Map.of("backupPassword", BACKUP_PASSWORD))
        .load();
  }

  public DatabaseSettings owner() {
    return new DatabaseSettings(url(), DatabaseSettings.OWNER, OWNER_PASSWORD);
  }

  public DatabaseSettings app() {
    return new DatabaseSettings(url(), DatabaseSettings.APP, APP_PASSWORD);
  }

  public DataSource ownerDataSource() {
    return new DriverManagerDataSource(url(), DatabaseSettings.OWNER, OWNER_PASSWORD);
  }

  public DataSource appDataSource() {
    return new DriverManagerDataSource(url(), DatabaseSettings.APP, APP_PASSWORD);
  }

  /** 控えを取る使い手（bouquet_backup）としてのつなぎ。 */
  public DataSource backupDataSource() {
    return new DriverManagerDataSource(url(), DatabaseSettings.BACKUP, BACKUP_PASSWORD);
  }

  /** 表の持ち主としての問い合わせ。準備と、結果の確かめに使う。 */
  public JdbcClient asOwner() {
    return JdbcClient.create(ownerDataSource());
  }

  /** ふだんの使い手としての問い合わせ。 */
  public JdbcClient asApp() {
    return JdbcClient.create(appDataSource());
  }

  public String url() {
    return "jdbc:postgresql://%s:%d/%s"
        .formatted(container.getHost(), container.getMappedPort(5432), name);
  }

  /** この入れ物。separateContainer で作ったものだけを止めてよい。 */
  public PostgreSQLContainer container() {
    return container;
  }

  /** その場で作る、使い捨てのパスワード。 */
  public static String randomPassword() {
    var bytes = new byte[16];
    new SecureRandom().nextBytes(bytes);
    return HexFormat.of().formatHex(bytes);
  }

  private static String randomBackupPassword() {
    var bytes = new byte[24];
    new SecureRandom().nextBytes(bytes);
    return HexFormat.of().formatHex(bytes);
  }

  private static PostgreSQLContainer start() {
    return start("fsync=off");
  }

  private static PostgreSQLContainer start(String writing) {
    var container =
        new PostgreSQLContainer("postgres:18.7")
            .withDatabaseName("bouquet")
            .withUsername(DatabaseSettings.OWNER)
            .withPassword(OWNER_PASSWORD)
            .withEnv("DB_APP_PASSWORD", APP_PASSWORD)
            .withCopyFileToContainer(
                MountableFile.forHostPath("docker/db/01-create-app-user.sh", 0755),
                "/docker-entrypoint-initdb.d/01-create-app-user.sh")
            .withCreateContainerCmdModifier(command ->
                command.withName(
                    "bouquet-pure-test-db-" + UUID.randomUUID().toString().substring(0, 8)))
            .withCommand("postgres", "-c", "max_connections=200", "-c", writing);
    container.start();
    return container;
  }

  /** 使うときに初めて起動する。 */
  private static final class Holder {
    static final PostgreSQLContainer CONTAINER = start();
  }
}
