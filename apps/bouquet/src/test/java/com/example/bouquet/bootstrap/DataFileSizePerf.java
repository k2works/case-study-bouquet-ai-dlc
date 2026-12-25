package com.example.bouquet.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.PerfReport;
import com.zaxxer.hikari.HikariDataSource;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

/** 上限いっぱいの受注を入れたあとの、データのファイルの大きさ（U4 の SC13、NFR2.14）。ふだんの検査には入れず、bouquet:perf で動かす。 */
@DisplayName("上限いっぱいの受注のあとの、データのファイルの大きさ")
class DataFileSizePerf {

  /** 上限（NFR2.14）。2026-12-23 に 300 MB から 350 MB にした。超えたら、上限は変えずに依頼者に報告する。 */
  private static final long LIMIT_BYTES = 350L * 1000 * 1000;

  @TempDir Path varDir;

  private final PerfReport report = new PerfReport();

  @Test
  @DisplayName("写真付きの花束 50 種類と上限いっぱいの受注 1,000 件を入れ、止めて詰め、起動し直してもう一度止めたあと、データのファイルが 350 MB 以下")
  void staysWithinLimit() {
    PerfSeed.insert(varDir);
    long inserted = databaseBytes();
    stopWithCompaction();
    long compacted = databaseBytes();
    // 起動し直す（作り直しの仕組みの移し替えも動く）。もう一度止めて詰める
    stopWithCompaction();
    long restarted = databaseBytes();
    report.note("データ：写真付きの花束 %d 種類、上限いっぱいの受注 %d 件".formatted(PerfSeed.BOUQUETS, PerfSeed.ORDERS));
    report.note(
        "データのファイルの大きさ：入れた直後 %.1f MB、止めて詰めたあと %.1f MB、起動し直して止めたあと %.1f MB（上限 350 MB）"
            .formatted(inserted / 1e6, compacted / 1e6, restarted / 1e6));
    report.write("data-file-size.md", "上限いっぱいの受注のあとのデータのファイル（SC13、NFR2.14）");

    assertThat(restarted).isLessThanOrEqualTo(LIMIT_BYTES);
  }

  /** 画面のアプリを止めるときと同じく、データのファイルを詰めてから閉じる。 */
  private void stopWithCompaction() {
    try (AnnotationConfigApplicationContext context =
        StaffSeed.open(varDir, ResetConfiguration.class)) {
      new DatabaseCompaction(context.getBean(HikariDataSource.class)).compact();
    }
  }

  private long databaseBytes() {
    try (Stream<Path> files = Files.walk(varDir)) {
      return files
          .filter(file -> file.getFileName().toString().endsWith(".db"))
          .mapToLong(DataFileSizePerf::size)
          .sum();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static long size(Path file) {
    try {
      return Files.size(file);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
