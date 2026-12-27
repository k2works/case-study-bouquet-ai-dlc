package bouquet.performance;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.ordering.Ordering;
import bouquet.privacy.PrivacyProtection;
import bouquet.testing.Staff;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.jdbc.core.simple.JdbcClient;

/** 期限の消去の区切りと 5 年分の速さ（NFR1.50、NFR1.51。Step 37）。結果は build/reports/performance/u8-retention.md。 */
@Tag("u8")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@DisplayName("期限の消去の速さ（NFR1.50、NFR1.51）")
class PrivacyRetentionPerformance {
  private static final LocalDate TODAY = LocalDate.of(2026, 4, 1);
  private static final Measurements MEASUREMENTS = new Measurements();

  private static TestDatabase database;
  private static TestApp app;
  private static JdbcClient owner;
  private static Ordering ordering;

  @BeforeAll
  static void start() throws IOException {
    var ledger = Files.createTempDirectory(Path.of("build"), "perf-u8r-ledger");
    var backups = Files.createTempDirectory(Path.of("build"), "perf-u8r-backups");
    database = TestDatabase.durable();
    app =
        TestApp.withoutWeb(
            database.app(),
            new TestClock("2026-04-01T00:15:00Z"),
            "bouquet.ledger.directory=" + ledger,
            "bouquet.backup.directory=" + backups);
    Staff.createSatoWithPassword(app);
    owner = database.asOwner();
    ScaleData.insert(owner, TODAY);
    PrivacyScaleData.insert(owner, TODAY);
    PrivacyScaleData.expiredOrders(owner, TODAY);
    ordering = app.get(Ordering.class);
    MEASUREMENTS.note(
        "負荷平均（測る前）: " + ManagementFactory.getOperatingSystemMXBean().getSystemLoadAverage());
  }

  @AfterAll
  static void stop() throws IOException {
    MEASUREMENTS.write(
        Path.of("build/reports/performance/u8-retention.md"),
        "U8 の期限の消去の速さ",
        PrivacyScaleData.ADDED);
    app.close();
    database.container().stop();
  }

  /** 区切りの件数 size で、約 5,000 件を、続きの印をたどって消す。1 区切りごとの時間（ミリ秒）を返す。 */
  private static List<Long> phase(int size, String[] cursor) {
    var millis = new ArrayList<Long>();
    var erased = 0;
    while (erased < 5_000) {
      var started = System.nanoTime();
      var result = ordering.anonymizeExpiredOrders(TODAY, size, cursor[0]);
      var taken = Duration.ofNanos(System.nanoTime() - started).toMillis();
      millis.add(taken);
      erased += result.orderNumbers().size();
      cursor[0] = result.next();
      if (result.next() == null) {
        break;
      }
    }
    return millis;
  }

  private static long percentile95(List<Long> values) {
    var sorted = values.stream().sorted().toList();
    return sorted.get((int) Math.ceil(sorted.size() * 0.95) - 1);
  }

  @Test
  @Order(1)
  @DisplayName("区切りの取引は、250、500、1,000 件のどれでも、95% が 1.5 秒以内、最大 3 秒以内（NFR1.50）")
  void chunkTransactionsAreShort() {
    var cursor = new String[1];
    for (var size : new int[] {250, 500, 1_000}) {
      var millis = phase(size, cursor);
      var worst = millis.stream().mapToLong(Long::longValue).max().orElseThrow();
      var p95 = percentile95(millis);
      MEASUREMENTS.note(
          "区切り %d 件: %d 回、95%% %d ミリ秒、最大 %d ミリ秒、合計 %d ミリ秒"
              .formatted(
                  size,
                  millis.size(),
                  p95,
                  worst,
                  millis.stream().mapToLong(Long::longValue).sum()));
      assertThat(p95).as("区切り " + size + " の 95%").isLessThanOrEqualTo(1_500);
      assertThat(worst).as("区切り " + size + " の最大").isLessThanOrEqualTo(3_000);
    }
  }

  @Test
  @Order(2)
  @DisplayName("たまった日の残りを、実際の区切りで全部消す。全体の時間を記録する")
  void backlogIsErased() {
    var started = System.nanoTime();
    var counts = app.get(PrivacyProtection.class).runRetention();
    var taken = Duration.ofNanos(System.nanoTime() - started);
    MEASUREMENTS.note("たまった日の残りの期限の消去（runRetention）: " + taken.toMillis() + " ミリ秒、" + counts);
    assertThat(taken).isLessThanOrEqualTo(Duration.ofMinutes(10));
    assertThat(ordering.anonymizeExpiredOrders(TODAY, 500, null).orderNumbers()).isEmpty();
  }

  @Test
  @Order(3)
  @DisplayName("5 年分の上でも、対象がない日は 95% が 0.1 秒以内、対象 100 件の日は 95% が 1 秒以内（NFR1.51）")
  void fiveYearsStayFast() {
    PrivacyScaleData.fiveYears(owner, TODAY);
    for (var round = 0; round < 100; round++) {
      MEASUREMENTS.measure("5 年分 対象がない日", () -> ordering.anonymizeExpiredOrders(TODAY, 500, null));
    }
    for (var day = 0; day < 20; day++) {
      PrivacyScaleData.insertHistory(owner, TODAY, 400_001 + day * 100, 100, 0, 365);
      MEASUREMENTS.measure(
          "5 年分 対象 100 件の日", () -> ordering.anonymizeExpiredOrders(TODAY, 500, null));
    }
    MEASUREMENTS.assertWithin("5 年分 対象がない日", 100, Duration.ofMillis(100));
    MEASUREMENTS.assertWithin("5 年分 対象 100 件の日", 20, Duration.ofSeconds(1));
  }
}
