package bouquet.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import bouquet.testing.TestLog;
import bouquet.testing.WebClient;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.scheduling.config.FixedRateTask;
import org.springframework.scheduling.config.ScheduledTaskHolder;

@Tag("u2")
@DisplayName("写真の置き場所の、起動のときの確かめと、片付けの時刻（F22、BR9.5、NFR9.6、NFR14.5）")
class PhotoMaintenanceTest {
  @TempDir private Path parent;

  private final TestDatabase database = TestDatabase.migrated();

  @Test
  @DisplayName("置き場所がなければ作る。片付けは起動の 1 分後と、その後 24 時間ごと")
  void preparesDirectoryAndSchedule() throws IOException {
    var directory = parent.resolve("photos");

    try (var app = start(directory)) {
      assertThat(directory).isDirectory();
      assertThat(app.get(ScheduledTaskHolder.class).getScheduledTasks())
          .filteredOn(scheduled -> scheduled.toString().contains("PhotoMaintenance"))
          .singleElement()
          .satisfies(scheduled -> {
            assertThat(scheduled.toString()).contains("PhotoMaintenance.cleanUp");
            var task = (FixedRateTask) scheduled.getTask();
            assertThat(task.getInitialDelayDuration()).isEqualTo(Duration.ofMinutes(1));
            assertThat(task.getIntervalDuration()).isEqualTo(Duration.ofHours(24));
          });
    }

    assertThat(TestLog.read(parent.resolve("logs")).events("photo.")).isEmpty();
  }

  @Test
  @DisplayName("置き場所に書けなくても起動し、動いているかの確かめも成功する。書けないことを警告で残す")
  void startsWithoutWritableDirectory() throws IOException {
    var directory = Files.createDirectory(parent.resolve("photos"));
    Files.setPosixFilePermissions(directory, PosixFilePermissions.fromString("r-x------"));

    try (var app = start(directory)) {
      assertThat(new WebClient(app.port()).get("/health/ready").statusCode()).isEqualTo(200);
    } finally {
      Files.setPosixFilePermissions(directory, PosixFilePermissions.fromString("rwx------"));
    }

    var line = TestLog.read(parent.resolve("logs")).last("photo.storage-unavailable");
    assertThat(line.get("level").asString()).isEqualTo("WARN");
    assertThat(line.get("error").get("type").asString())
        .isEqualTo("java.nio.file.AccessDeniedException");
    assertThat(line.toString()).doesNotContain(directory.toString());
  }

  private TestApp start(Path directory) {
    return TestApp.web(
        database.app(),
        new TestClock("2026-04-01T00:00:00Z"),
        "bouquet.photo-directory=" + directory,
        "bouquet.log-directory=" + parent.resolve("logs"));
  }
}
