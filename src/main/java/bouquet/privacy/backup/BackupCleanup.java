package bouquet.privacy.backup;

import bouquet.privacy.calculation.BackupNames;
import bouquet.privacy.calculation.BackupRetention;
import java.io.IOException;
import java.nio.file.Files;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** 30 日たった控えの消去（BR49.2）。種類を問わず、決めた形の名前の控えだけを消す。控え、一覧の順に消す。消せなかったものは残して失敗として返す。 */
@Component
public class BackupCleanup {
  private static final Logger LOG = LoggerFactory.getLogger(BackupCleanup.class);

  private final BackupCatalog catalog;

  BackupCleanup(BackupCatalog catalog) {
    this.catalog = catalog;
  }

  /**
   * 消した控えと、消せなかった控え。
   *
   * @param deleted 消した控えの名前
   * @param failed 消せなかった控えの名前
   */
  public record Result(List<String> deleted, List<String> failed) {}

  /** 今日（日本時間）が、作った日に 30 日を足した日以降の控えを消す。 */
  public Result run(LocalDate today) {
    var deleted = new ArrayList<String>();
    var failed = new ArrayList<String>();
    for (var entry : catalog.list()) {
      if (!BackupRetention.isDue(entry.createdOn(), today)) {
        continue;
      }
      var dump = catalog.directory().resolve(entry.name());
      var manifest = catalog.directory().resolve(BackupNames.manifestNameOf(entry.name()));
      try {
        Files.deleteIfExists(dump);
        Files.deleteIfExists(manifest);
        deleted.add(entry.name());
      } catch (IOException e) {
        failed.add(entry.name());
        LOG.atError()
            .addKeyValue("event", "backup.cleanup-failed")
            .setCause(e)
            .log("古い控えを消せませんでした。残して知らせます。");
      }
    }
    if (!deleted.isEmpty()) {
      LOG.atInfo()
          .addKeyValue("event", "backup.cleanup-completed")
          .addKeyValue("deleted", deleted.size())
          .log("古い控えを消しました。");
    }
    return new Result(List.copyOf(deleted), List.copyOf(failed));
  }
}
