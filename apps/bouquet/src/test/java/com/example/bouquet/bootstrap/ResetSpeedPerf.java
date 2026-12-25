package com.example.bouquet.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.PerfReport;
import com.example.bouquet.inventory.application.Inventory;
import com.example.bouquet.ordering.application.Ordering;
import com.example.bouquet.productcatalog.application.ProductCatalog;
import com.example.bouquet.shared.JapanClock;
import com.example.bouquet.shared.operationlog.OperationLog;
import com.zaxxer.hikari.HikariDataSource;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;

/** 写真の多いデータからの作り直しの時間。ふだんの検査には入れず、bouquet:perf で動かす（NFR13.8、PD17）。 */
@DisplayName("写真 50 枚のデータからの作り直し")
class ResetSpeedPerf {

  private static final int ROUNDS = 3;
  private static final Duration LIMIT = Duration.ofMinutes(1);
  private static final String OPERATION = "作り直し（写真 50 枚のデータから。詰める時間を含む）";

  @TempDir Path varDir;

  private final PerfReport report = new PerfReport();

  @Test
  @DisplayName("写真のある花束 50 種類のデータを、3 回とも 1 分以内に架空のデータだけの状態に作り直す")
  void rebuildsWithinOneMinute() {
    List<String> sizes = new ArrayList<>();
    for (int round = 0; round < ROUNDS; round++) {
      PerfSeed.insert(varDir);
      long before = databaseBytes();
      try (AnnotationConfigApplicationContext context =
          StaffSeed.open(varDir, ResetConfiguration.class)) {
        boolean rebuilt = report.measure(OPERATION, () -> reset(context));
        assertThat(rebuilt).isTrue();
      }
      sizes.add("%.1f MB から %.1f KB".formatted(before / 1e6, databaseBytes() / 1e3));
    }
    report.note("データのファイルの大きさ：" + String.join("、", sizes));
    report.note("合格は、3 回とも 1 分以内であること");
    report.write("reset.md", "写真 50 枚のデータからの作り直し（NFR13.8）");

    assertThat(report.times().get(OPERATION))
        .hasSize(ROUNDS)
        .allMatch(time -> time.compareTo(LIMIT) <= 0);
  }

  private boolean reset(AnnotationConfigApplicationContext context) {
    SampleData sampleData =
        new SampleData(
            context.getBean(ProductCatalog.class),
            context.getBean(Inventory.class),
            context.getBean(Ordering.class));
    return new ResetCommand(
            new FakeTerminal(true, "はい"),
            DatabaseFile.location(varDir),
            new DatabaseSchema(context.getBean(JdbcClient.class)),
            sampleData::insert,
            new DatabaseCompaction(context.getBean(HikariDataSource.class)),
            context.getBean(JapanClock.class),
            context.getBean(OperationLog.class))
        .run();
  }

  private long databaseBytes() {
    try (Stream<Path> files = Files.walk(varDir)) {
      return files
          .filter(file -> file.getFileName().toString().endsWith(".db"))
          .mapToLong(ResetSpeedPerf::size)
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
