package bouquet.privacy;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.accounts.Accounts;
import bouquet.shared.ServiceFlag;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import java.nio.file.Files;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u8")
@DisplayName("起動のときの休止の旗の決め方（印を先に、次に表。BR48.1、BR48.2。NFR3.47、NFR7.49）")
class ServiceFlagInitializerTest {
  private static PrivacyCase privacy;
  private static TestApp recording;
  private static final List<String> QUERIES = new ArrayList<>();

  private final ServiceFlag flag = new ServiceFlag();
  private final AtomicInteger redone = new AtomicInteger();

  @BeforeAll
  static void start() {
    privacy = new PrivacyCase();
    recording =
        TestApp.recordingQueries(
            privacy.database.app(),
            new TestClock(PrivacyCase.NOW),
            QUERIES,
            "bouquet.ledger.directory=" + privacy.ledgerDirectory);
  }

  @AfterAll
  static void stop() {
    recording.close();
    privacy.close();
  }

  @BeforeEach
  void prepare() {
    privacy.clear();
    privacy.owner().sql("UPDATE service_state SET is_suspended = false, reason = NULL").update();
    privacy.app.get(RestoreMarkerStore.class).clear();
    QUERIES.clear();
  }

  private ServiceFlagInitializer initializer(TestApp app) {
    return new ServiceFlagInitializer(
        app.get(RestoreMarkerStore.class),
        app.get(Accounts.class),
        flag,
        () -> redone.incrementAndGet());
  }

  private void marker(String stage) {
    privacy
        .app
        .get(RestoreMarkerStore.class)
        .write(
            new RestoreMarker(
                stage,
                "a".repeat(32),
                0,
                null,
                "x.dump",
                "",
                false,
                Instant.parse(PrivacyCase.NOW)));
  }

  private void tableSuspended() {
    privacy
        .owner()
        .sql("UPDATE service_state SET is_suspended = true, reason = 'restore-redo'")
        .update();
  }

  private boolean tableIsSuspended() {
    return privacy.count("SELECT count(*) FROM service_state WHERE is_suspended") == 1;
  }

  private boolean queriedTheTable() {
    return QUERIES.stream().anyMatch(name -> name.contains("ServiceState"));
  }

  @Test
  @DisplayName("印なし、表も休止でない: ふだん。旗は立たない")
  void noMarkerNotSuspended() {
    initializer(privacy.app).initialize();

    assertThat(flag.isSuspended()).isFalse();
    assertThat(redone.get()).isZero();
  }

  @Test
  @DisplayName("印なしで表だけが休止: 休止のまま（印がない）。消し直しはしない")
  void noMarkerButTableSuspended() {
    tableSuspended();

    initializer(privacy.app).initialize();

    assertThat(flag.reason()).isEqualTo(ServiceFlag.MARKER_MISSING);
    assertThat(redone.get()).isZero();
    assertThat(tableIsSuspended()).isTrue();
  }

  @Test
  @DisplayName("印が戻している途中（表は休止でない）: 表に書かず、消し直しも行わず、旗だけ立てる。表は読まない")
  void restoringMarkerWithTableOpen() {
    marker(RestoreMarker.RESTORING);

    initializer(recording).initialize();

    assertThat(flag.reason()).isEqualTo(ServiceFlag.RESTORING);
    assertThat(tableIsSuspended()).isFalse();
    assertThat(redone.get()).isZero();
    assertThat(queriedTheTable()).as("印が戻している途中なら、表を読まない").isFalse();
  }

  @Test
  @DisplayName("印が戻している途中（表も休止）: 旗は restoring。表は変わらず、消し直しも行わない")
  void restoringMarkerWithTableSuspended() {
    marker(RestoreMarker.RESTORING);
    tableSuspended();

    initializer(privacy.app).initialize();

    assertThat(flag.reason()).isEqualTo(ServiceFlag.RESTORING);
    assertThat(tableIsSuspended()).isTrue();
    assertThat(redone.get()).isZero();
  }

  @Test
  @DisplayName("印が読めない: restoring として扱い、休止にする")
  void unreadableMarker() throws Exception {
    privacy.app.get(LedgerFiles.class).ensureDirectories();
    Files.writeString(privacy.ledgerDirectory.resolve("restore-marker.json"), "not json");

    initializer(privacy.app).initialize();

    assertThat(flag.reason()).isEqualTo(ServiceFlag.RESTORING);
    assertThat(redone.get()).isZero();
    privacy.clearLedger();
  }

  @Test
  @DisplayName("印が消し直している途中（表は休止でない）: 旗を立て、休止を表に書き、消し直しを行う")
  void redoingMarkerWithTableOpen() {
    marker(RestoreMarker.REDOING);

    initializer(privacy.app).initialize();

    assertThat(flag.reason()).isEqualTo(ServiceFlag.REDOING);
    assertThat(tableIsSuspended()).isTrue();
    assertThat(redone.get()).isEqualTo(1);
  }

  @Test
  @DisplayName("印が消し直している途中（表も休止）: 旗を立て、休止はそのまま、消し直しを行う")
  void redoingMarkerWithTableSuspended() {
    marker(RestoreMarker.REDOING);
    tableSuspended();

    initializer(privacy.app).initialize();

    assertThat(flag.reason()).isEqualTo(ServiceFlag.REDOING);
    assertThat(tableIsSuspended()).isTrue();
    assertThat(redone.get()).isEqualTo(1);
  }
}
