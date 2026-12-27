package bouquet.privacy.backup;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.testing.TestDatabase;
import java.sql.SQLException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u8")
@DisplayName("勧告ロック（1 日 1 回の処理、控え、起動の続き、手元の命令が同じ鍵で使う。NFR7.48、NFR2.33）")
class AdvisoryLockTest {
  private final TestDatabase database = TestDatabase.migrated();

  @Test
  @DisplayName("同時に 2 つ取ろうとすると、1 つだけが取れる。閉じれば次が取れる")
  void onlyOneHoldsTheLock() throws SQLException {
    var first = AdvisoryLock.tryAcquire(database.app());
    assertThat(first).isPresent();
    assertThat(first.get().isHeld()).isTrue();

    assertThat(AdvisoryLock.tryAcquire(database.app())).isEmpty();

    first.get().close();
    assertThat(first.get().isHeld()).isFalse();
    try (var second = AdvisoryLock.tryAcquire(database.app()).orElseThrow()) {
      assertThat(second.isHeld()).isTrue();
    }
  }

  @Test
  @DisplayName("接続が切れれば、ロックは外れて、証拠は無効になる")
  void releasedWhenConnectionIsLost() throws SQLException {
    var lock = AdvisoryLock.tryAcquire(database.app()).orElseThrow();
    database
        .asOwner()
        .sql(
            "SELECT pg_terminate_backend(pid) FROM pg_stat_activity"
                + " WHERE application_name = 'bouquet-daily-lock'")
        .query()
        .listOfRows();

    assertThat(lock.isHeld()).isFalse();
    try (var next = AdvisoryLock.tryAcquire(database.app()).orElseThrow()) {
      assertThat(next.isHeld()).isTrue();
    }
    lock.close();
  }

  @Test
  @DisplayName("つなげなければ、取れなかったものとして空を返す")
  void emptyWhenDatabaseIsUnreachable() {
    var wrong =
        new bouquet.shared.database.DatabaseSettings(
            database.app().url(), "bouquet_app", "wrong-password");

    assertThat(AdvisoryLock.tryAcquire(wrong)).isEmpty();
  }

  @Test
  @DisplayName("別の鍵を使う仕組みとは干渉しない（接続は bouquet-daily-lock の 1 本だけ）")
  void usesOneNamedConnection() throws SQLException {
    try (var lock = AdvisoryLock.tryAcquire(database.app()).orElseThrow()) {
      var count =
          database
              .asOwner()
              .sql(
                  "SELECT count(*) FROM pg_stat_activity WHERE application_name = 'bouquet-daily-lock'")
              .query(Integer.class)
              .single();
      assertThat(count).isEqualTo(1);
      assertThat(lock.isHeld()).isTrue();
    }
  }
}
