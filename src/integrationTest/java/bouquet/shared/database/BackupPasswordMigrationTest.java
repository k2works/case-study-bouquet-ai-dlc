package bouquet.shared.database;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bouquet.shared.StartupException;
import bouquet.testing.TestDatabase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u8")
@DisplayName("移行の置き換えの値 DB_BACKUP_PASSWORD が届く道（NFR14.11、NFR3.51、NFR4.16）")
class BackupPasswordMigrationTest {
  private static int historyRows(TestDatabase database) {
    return database
        .asOwner()
        .sql(
            "SELECT count(*) FROM information_schema.tables WHERE table_name = 'flyway_schema_history'")
        .query(Integer.class)
        .single();
  }

  @Test
  @DisplayName("値なしで migrate() を呼ぶと、明示の例外で、表には触れない")
  void migrateWithoutPasswordIsRefused() {
    var target = TestDatabase.empty();

    assertThatThrownBy(() -> new DatabaseMigration(target.ownerDataSource()).migrate())
        .isInstanceOf(StartupException.class)
        .hasMessageContaining("DB_BACKUP_PASSWORD がありません");
    assertThat(historyRows(target)).isZero();
  }

  @Test
  @DisplayName("値なしでも、残りの数と確かめは使える（migrate --pending と起動時の verify）")
  void countAndVerifyNeedNoPassword() {
    var target = TestDatabase.migrated();
    var migration = new DatabaseMigration(target.appDataSource());

    assertThat(migration.countPending()).isZero();
    migration.verify();
  }

  @Test
  @DisplayName("形が [0-9a-f]{48} でない値は、移行の前に拒み、失敗の文に値を出さない")
  void badShapeIsRefusedBeforeMigrating() {
    var target = TestDatabase.empty();
    var secret = "SECRET-not-hex-" + "x".repeat(33);

    assertThatThrownBy(() -> new DatabaseMigration(target.ownerDataSource(), secret).migrate())
        .isInstanceOf(StartupException.class)
        .hasMessageContaining("DB_BACKUP_PASSWORD")
        .satisfies(failure -> assertThat(failure.toString()).doesNotContain(secret));
    assertThat(historyRows(target)).isZero();
  }

  @Test
  @DisplayName("長さが違う値も拒む（47 文字、49 文字、大文字、空）")
  void otherBadShapesAreRefused() {
    var target = TestDatabase.empty();
    for (var bad : new String[] {"a".repeat(47), "a".repeat(49), "A".repeat(48), ""}) {
      assertThatThrownBy(() -> new DatabaseMigration(target.ownerDataSource(), bad).migrate())
          .isInstanceOf(StartupException.class);
    }
    assertThat(historyRows(target)).isZero();
  }

  @Test
  @DisplayName("正しい形の値なら、移行が進む。テストの値は無作為で、固定の値を書かない")
  void goodPasswordMigrates() {
    var target = TestDatabase.empty();

    var applied =
        new DatabaseMigration(target.ownerDataSource(), TestDatabase.BACKUP_PASSWORD).migrate();

    assertThat(applied).isPositive();
    assertThat(TestDatabase.BACKUP_PASSWORD).matches("[0-9a-f]{48}");
  }
}
