package bouquet.privacy;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.shared.ServiceFlag;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import bouquet.testing.TestLog;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.ArrayList;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@Tag("u8")
@DisplayName("休止の間の、時計と起動で動く仕事（BR48.1、BR50.1。NFR7.49、NFR3.47）")
class SuspendedJobsTest {
  @TempDir private Path directory;

  private final TestDatabase database = TestDatabase.migrated();

  @Test
  @DisplayName("休止の旗が立っている間、写真の片付けは何も消さず、photo.cleanup-skipped を残す。休止を終えれば動く")
  void photoCleanupSkipsWhileSuspended() throws Exception {
    var queries = new ArrayList<String>();
    try (var app =
        TestApp.webRecordingQueries(
            database.app(),
            new TestClock("2026-12-25T17:00:00Z"),
            queries,
            "bouquet.log-directory=" + directory.resolve("logs"),
            "bouquet.photo-directory=" + directory.resolve("photos"),
            "bouquet.ledger.directory=" + directory.resolve("ledger"))) {
      var maintenance = app.context().getBean("photoMaintenance");
      var cleanUp = cleanUpOf(maintenance);
      var flag = app.get(ServiceFlag.class);

      flag.suspend(ServiceFlag.RESTORING);
      queries.clear();
      cleanUp.invoke(maintenance);

      assertThat(queries).as("休止の間は保存場所に触れない").isEmpty();
      assertThat(events("photo.cleanup-skipped")).isEqualTo(1);
      assertThat(events("photo.cleanup-finished")).isZero();

      flag.clear();
      cleanUp.invoke(maintenance);

      assertThat(events("photo.cleanup-finished")).isEqualTo(1);
    }
  }

  private int events(String name) throws IOException {
    return TestLog.read(directory.resolve("logs")).events(name).size();
  }

  private static Method cleanUpOf(Object maintenance) throws NoSuchMethodException {
    var method = maintenance.getClass().getDeclaredMethod("cleanUp");
    method.setAccessible(true);
    return method;
  }
}
