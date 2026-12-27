package bouquet.performance;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.privacy.ErasureOutcome;
import bouquet.privacy.LedgerScale;
import bouquet.privacy.PrivacyProtection;
import bouquet.shared.Actor;
import bouquet.shared.Result;
import bouquet.testing.Staff;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.jdbc.core.simple.JdbcClient;

/** 得意先の個人情報を消す操作の速さ（NFR1.47 から NFR1.49。Step 36）。結果は build/reports/performance/u8-erasure.md。 */
@Tag("u8")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@DisplayName("得意先の個人情報を消す操作の速さ（NFR1.47 から NFR1.49）")
class PrivacyErasurePerformance {
  private static final LocalDate TODAY = LocalDate.of(2026, 4, 1);
  private static final Actor STAFF = Actor.staff("sato", false);
  private static final int STANDARD = 120;
  private static final Measurements MEASUREMENTS = new Measurements();

  private static TestDatabase database;
  private static TestApp app;
  private static JdbcClient owner;
  private static Path ledger;
  private static PrivacyProtection privacy;

  @BeforeAll
  static void start() throws IOException {
    ledger = Files.createTempDirectory(Path.of("build"), "perf-u8-ledger");
    var backups = Files.createTempDirectory(Path.of("build"), "perf-u8-backups");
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
    PrivacyScaleData.bigCustomerEntries(owner);
    PrivacyScaleData.standardCustomers(owner, TODAY, STANDARD);
    owner.sql("ANALYZE").update();
    // 止まった求め 100 件（一覧の規模）。
    LedgerScale.write(
        ledger, 0, PrivacyScaleData.LEDGER_STANDARD, true, Instant.parse("2026-03-30T00:00:00Z"));
    privacy = app.get(PrivacyProtection.class);
    MEASUREMENTS.note(
        "負荷平均（測る前）: " + ManagementFactory.getOperatingSystemMXBean().getSystemLoadAverage());
  }

  @AfterAll
  static void stop() throws IOException {
    MEASUREMENTS.write(
        Path.of("build/reports/performance/u8-erasure.md"),
        "U8 の個人情報を消す操作の速さ",
        PrivacyScaleData.ADDED);
    app.close();
    database.container().stop();
  }

  private static int versionOf(String customer) {
    return owner
        .sql("SELECT version FROM customer WHERE customer_id = :c")
        .param("c", customer)
        .query(Integer.class)
        .single();
  }

  @Test
  @Order(1)
  @DisplayName("S9 の小窓（確かめ）と、止まった求めの一覧は、100 回で 95% が 2 秒以内（NFR1.47）")
  void windowIsFast() {
    for (var round = 0; round < 100; round++) {
      var customer = PrivacyScaleData.standardCustomer(1 + round % STANDARD);
      MEASUREMENTS.measure("S9 の小窓 previewErasure", () -> privacy.previewErasure(STAFF, customer));
      MEASUREMENTS.measure("S9 の止まった求めの一覧", () -> privacy.listStalledRequests(STAFF));
    }
    for (var round = 0; round < 100; round++) {
      MEASUREMENTS.measure(
          "S9 の小窓 受注 1,000 件の得意先",
          () -> privacy.previewErasure(STAFF, PrivacyScaleData.BIG_CUSTOMER));
      MEASUREMENTS.measure(
          "S9 の小窓 出荷前の受注がある得意先",
          () -> privacy.previewErasure(STAFF, PrivacyScaleData.BUSY_CUSTOMER));
    }
    MEASUREMENTS.assertWithin("S9 の", 100, Duration.ofSeconds(2));
  }

  @Test
  @Order(2)
  @DisplayName("標準の得意先（受注 3 件）の求めは、95% が 2 秒以内。求めの記録 1 回の書き込みは 95% が 0.05 秒以内（NFR1.48）")
  void standardRequestIsFast() {
    for (var n = 1; n <= STANDARD - 20; n++) {
      var customer = PrivacyScaleData.standardCustomer(n);
      var version = versionOf(customer);
      var outcome =
          MEASUREMENTS.measure(
              "標準の得意先の求め requestErasure", () -> privacy.requestErasure(STAFF, customer, version));
      assertThat(outcome).isInstanceOf(Result.Done.class);
      assertThat(((Result.Done<ErasureOutcome>) outcome).value().result())
          .isEqualTo(ErasureOutcome.Kind.COMPLETED);
    }
    for (var n = 0; n < 100; n++) {
      var first = 10_000 + n;
      MEASUREMENTS.measure(
          "求めの記録の書き込み 1 回（ledger）",
          () -> {
            LedgerScale.write(ledger, first, 1, true, Instant.parse("2026-03-30T00:00:00Z"));
            return null;
          });
    }
    MEASUREMENTS.assertWithin("標準の得意先の求め", 100, Duration.ofSeconds(2));
    MEASUREMENTS.assertWithin("求めの記録の書き込み", 100, Duration.ofMillis(50));
  }

  @Test
  @Order(3)
  @DisplayName("受注 1,000 件、操作の記録 8,000 行の得意先の求めは、3 秒以内（NFR1.49）")
  void bigRequestIsWithinThreeSeconds() {
    var version = versionOf(PrivacyScaleData.BIG_CUSTOMER);
    var started = System.nanoTime();
    var outcome = privacy.requestErasure(STAFF, PrivacyScaleData.BIG_CUSTOMER, version);
    var taken = Duration.ofNanos(System.nanoTime() - started);
    MEASUREMENTS.note("受注 1,000 件の得意先の求め: " + taken.toMillis() + " ミリ秒（結果 " + outcome + "）");
    assertThat(outcome).isInstanceOf(Result.Done.class);
    assertThat(((Result.Done<ErasureOutcome>) outcome).value().result())
        .isEqualTo(ErasureOutcome.Kind.COMPLETED);
    assertThat(taken).isLessThanOrEqualTo(Duration.ofSeconds(3));
    var left =
        owner
            .sql(
                "SELECT count(*) FROM operation_entry WHERE customer_id = :c AND personal_content IS NOT NULL")
            .param("c", PrivacyScaleData.BIG_CUSTOMER)
            .query(Integer.class)
            .single();
    assertThat(left).isZero();
  }
}
