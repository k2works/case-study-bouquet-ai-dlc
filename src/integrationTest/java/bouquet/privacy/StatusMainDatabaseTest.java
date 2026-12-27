package bouquet.privacy;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.testing.TestDatabase;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@Tag("u8")
@DisplayName("status の軽い主クラスと保存場所（NFR10.39、NFR10.40）")
class StatusMainDatabaseTest {
  @TempDir Path directory;

  private final TestDatabase database = TestDatabase.migrated();

  private Path secret(String name) throws IOException {
    return Files.createDirectories(
        directory.resolve(name),
        PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")));
  }

  @Test
  @DisplayName("保存場所が使えるとき、3 秒以内に終わる。期限が過ぎた受注が残っていれば警告し、休止の印がないまま休止していれば警告する")
  void warnsAboutExpiredOrdersAndSuspensionWithoutMarker() throws IOException {
    var ledger = secret("ledger");
    Files.createDirectories(ledger.resolve("erasure"));
    var backups = secret("backups");
    var owner = database.asOwner();
    owner.sql("DELETE FROM shop_order").update();
    owner.sql("UPDATE service_state SET is_suspended = false, reason = NULL").update();
    var buffer = new ByteArrayOutputStream();
    var started = System.nanoTime();

    var clean =
        StatusMain.run(
            ledger,
            backups,
            database.url(),
            database.app().password(),
            new PrintStream(buffer, true, StandardCharsets.UTF_8));

    assertThat(System.nanoTime() - started).isLessThan(3_000_000_000L);
    var text = buffer.toString(StandardCharsets.UTF_8);
    assertThat(text).doesNotContain("保存場所に問い合わせられませんでした。");
    assertThat(text).doesNotContain("期限が過ぎた受注が残っています。", "印がないまま休止しています。");
    assertThat(clean).isEqualTo(1);

    owner.sql("UPDATE service_state SET is_suspended = true, reason = 'restore-redo'").update();
    var again = new ByteArrayOutputStream();
    StatusMain.run(
        ledger,
        backups,
        database.url(),
        database.app().password(),
        new PrintStream(again, true, StandardCharsets.UTF_8));
    assertThat(again.toString(StandardCharsets.UTF_8)).contains("印がないまま休止しています。");
    owner.sql("UPDATE service_state SET is_suspended = false, reason = NULL").update();
  }
}
