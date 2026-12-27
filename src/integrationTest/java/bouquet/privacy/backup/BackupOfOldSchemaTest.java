package bouquet.privacy.backup;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.testing.ContainerToolRunner;
import bouquet.testing.TestDatabase;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 上げる前の写しは、まだ受注や発注の表がない古い版の保存場所からも取れなければならない。 */
@Tag("u8")
@DisplayName("古い表の保存場所から取る、上げる前の写し（NFR14.4、BR49.1）")
class BackupOfOldSchemaTest {
  private static final Instant NOW = Instant.parse("2026-12-26T17:30:00Z");
  private static final LockProof HELD = () -> true;

  @TempDir private Path directory;

  @Test
  @DisplayName("番号 1 までしかない保存場所でも、上げる前の写しを取れる。件数は 0、表の変更の番号は 1")
  void backsUpDatabaseWithoutLaterTables() {
    var database = TestDatabase.empty();
    TestDatabase.flywayTo(database.ownerDataSource(), "1").migrate();
    var runner = new ContainerToolRunner(database.container().getContainerId());
    var service =
        new BackupService(
            runner,
            Clock.fixed(NOW, ZoneOffset.UTC),
            directory,
            "test-1.0",
            Duration.ofMinutes(10),
            () -> Long.MAX_VALUE);

    var result = service.create(BackupKind.UPGRADE, database.owner(), HELD, false);

    assertThat(result).isInstanceOf(BackupResult.Created.class);
    var manifest = ((BackupResult.Created) result).manifest();
    assertThat(manifest.schemaVersion()).isEqualTo(1);
    assertThat(manifest.orderCount()).isZero();
    assertThat(manifest.stockLotCount()).isZero();
    assertThat(manifest.purchaseOrderCount()).isZero();
  }
}
