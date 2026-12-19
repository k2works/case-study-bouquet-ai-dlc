package bouquet.shared.logging;

import bouquet.shared.BusinessCalendar;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 30 日を過ぎた動作の記録を、起動のときに消す（NFR10.4）。
 *
 * <p>動いている間の片付けは Logback が行う。ただし、長く止めていた間に古くなったファイルは Logback が見ないため、ここで消す。
 */
@Component
public class LogRetention {
  private static final Logger LOG = LoggerFactory.getLogger(LogRetention.class);
  private static final Pattern NAME = Pattern.compile("bouquet\\.(\\d{4}-\\d{2}-\\d{2})\\.json");
  private static final int DAYS = 30;

  private final Path directory;
  private final Clock clock;

  LogRetention(@Value("${bouquet.log-directory}") String directory, Clock clock) {
    this.directory = Path.of(directory);
    this.clock = clock;
  }

  /** 片付けに失敗しても、起動は続ける。 */
  public void deleteOldFiles() {
    var oldestKept = LocalDate.ofInstant(clock.instant(), BusinessCalendar.ZONE).minusDays(DAYS);
    try (var files = Files.newDirectoryStream(directory)) {
      for (var file : files) {
        if (isOlderThan(oldestKept, file)) {
          Files.deleteIfExists(file);
        }
      }
    } catch (IOException e) {
      LOG.atWarn().addKeyValue("event", "log.cleanup-failed").setCause(e).log("古い動作の記録を消せませんでした。");
    }
  }

  private static boolean isOlderThan(LocalDate oldestKept, Path file) {
    var name = NAME.matcher(file.getFileName().toString());
    if (!name.matches()) {
      return false;
    }
    try {
      return LocalDate.parse(name.group(1)).isBefore(oldestKept);
    } catch (DateTimeException e) {
      // 日付の形をしているが、ない日付。この仕組みが作ったものではない。
      return false;
    }
  }
}
