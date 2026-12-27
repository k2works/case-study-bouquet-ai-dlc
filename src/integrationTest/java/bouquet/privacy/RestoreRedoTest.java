package bouquet.privacy;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.accounts.Accounts;
import bouquet.ordering.Ordering;
import bouquet.privacy.backup.BackupCatalog;
import bouquet.privacy.backup.BackupManifest;
import bouquet.privacy.calculation.ErasureProgress;
import bouquet.shared.Result;
import bouquet.shared.ServiceFlag;
import java.io.IOException;
import java.nio.file.Files;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u8")
@DisplayName("戻した後の消し直しと確かめ（BR49.4、BR49.5、BR48.3。NFR7.50、NFR7.51、NFR9.18、NFR5.13）")
class RestoreRedoTest {
  private static PrivacyCase privacy;

  @BeforeAll
  static void start() {
    privacy = new PrivacyCase();
  }

  @AfterAll
  static void stop() {
    privacy.close();
  }

  @BeforeEach
  void prepare() {
    privacy.clear();
    privacy.owner().sql("UPDATE service_state SET is_suspended = false, reason = NULL").update();
    privacy.app.get(RestoreMarkerStore.class).clear();
    privacy.app.get(ServiceFlag.class).clear();
  }

  private ErasureLedger ledger() {
    return privacy.app.get(ErasureLedger.class);
  }

  /** 求めを、確かめ中から指定の進み具合まで、決めた順に書く。 */
  private void request(String customerId, ErasureProgress progress) {
    var requestId = ErasureLedger.newRequestId();
    var path =
        switch (progress) {
          case CHECKING -> List.of(ErasureProgress.CHECKING);
          case DECLINED -> List.of(ErasureProgress.CHECKING, ErasureProgress.DECLINED);
          case EXECUTING -> List.of(ErasureProgress.CHECKING, ErasureProgress.EXECUTING);
          case COMPLETED ->
              List.of(
                  ErasureProgress.CHECKING, ErasureProgress.EXECUTING, ErasureProgress.COMPLETED);
        };
    for (var step : path) {
      ledger()
          .write(
              requestId,
              customerId,
              step,
              PrivacyCase.TODAY,
              Instant.parse(PrivacyCase.NOW),
              step == ErasureProgress.DECLINED ? Optional.of("unshipped") : Optional.empty());
    }
  }

  private void marker(String stage, long floor, String backup) {
    privacy
        .app
        .get(RestoreMarkerStore.class)
        .write(
            new RestoreMarker(
                stage,
                "a".repeat(32),
                floor,
                "bouquet-20261226-010101.dump",
                backup,
                "",
                false,
                Instant.parse(PrivacyCase.NOW)));
  }

  private RestoreRedo redoWith(RestoreChecks checks) {
    var app = privacy.app;
    return new RestoreRedo(
        app.get(bouquet.catalog.ProductPhotos.class),
        app.get(RestoreMarkerStore.class),
        app.get(Accounts.class),
        app.get(Ordering.class),
        app.get(Retention.class),
        app.get(ErasureService.class),
        app.get(ErasureStore.class),
        checks,
        app.get(ServiceFlag.class),
        app.get(java.time.Clock.class));
  }

  private RestoreChecks realChecks() {
    return privacy.app.get(RestoreChecks.class);
  }

  /** 1 つの確かめだけを失敗させる確かめ。 */
  private RestoreChecks failing(String which) {
    var real = realChecks();
    var app = privacy.app;
    return new RestoreChecks(
        app.get(ErasureStore.class),
        app.get(ErasureService.class),
        app.get(Retention.class),
        app.get(BackupCatalog.class),
        app.context().getBeanProvider(ReconciliationCheck.class)) {
      @Override
      Optional<String> counts(RestoreMarker marker) {
        return which.equals(COUNTS) ? Optional.of("x") : real.counts(marker);
      }

      @Override
      Optional<String> reconciled() {
        return which.equals(RECONCILIATION) ? Optional.of("x") : real.reconciled();
      }

      @Override
      Optional<String> personalInfoGone(LocalDate today) {
        return which.equals(PERSONAL_INFO) ? Optional.of("x") : real.personalInfoGone(today);
      }

      @Override
      Optional<String> noneChecking() {
        return which.equals(CHECKING) ? Optional.of("x") : real.noneChecking();
      }
    };
  }

  private boolean serviceSuspended() {
    return privacy.count("SELECT count(*) FROM service_state WHERE is_suspended") == 1;
  }

  @Test
  @DisplayName("消し直す、期限の消去、ログインの状態の終了、連番を進める。確かめがすべて成功して、休止を終える")
  void redoesEverythingAndResumes() throws IOException {
    var erased = privacy.customer();
    var other = privacy.customer();
    // 受付済みで届け日が過ぎたもの。使用予定と突き合わせる範囲の外で、結束の記録もいらない。
    privacy.order("O000001", erased, "accepted", LocalDate.of(2026, 12, 20));
    privacy.order("O000002", other, "accepted", LocalDate.of(2026, 12, 21));
    privacy.order("O000003", other, "accepted", LocalDate.of(2024, 1, 10));
    privacy.draft(erased);
    privacy.session(other);
    request(erased, ErasureProgress.COMPLETED);
    marker(RestoreMarker.REDOING, 500_000, "bouquet-x.dump");

    var report = privacy.app.get(PrivacyProtection.class).redoAfterRestore();

    assertThat(report.succeeded()).as(report.failedChecks().toString()).isTrue();
    assertThat(report.erasedAgain()).isEqualTo(1);
    assertThat(privacy.count("SELECT count(*) FROM customer WHERE anonymized_at IS NOT NULL"))
        .isEqualTo(1);
    assertThat(
            privacy.count(
                "SELECT count(*) FROM shop_order WHERE customer_id = '"
                    + erased
                    + "'"
                    + " AND anonymized_at IS NULL"))
        .isZero();
    assertThat(
            privacy.count(
                "SELECT count(*) FROM shop_order WHERE order_number = 'O000002'"
                    + " AND anonymized_at IS NULL"))
        .isEqualTo(1);
    assertThat(
            privacy.count(
                "SELECT count(*) FROM shop_order WHERE order_number = 'O000003'"
                    + " AND anonymized_at IS NOT NULL"))
        .as("期限が過ぎた受注")
        .isEqualTo(1);
    assertThat(privacy.count("SELECT count(*) FROM customer_session")).isZero();
    assertThat(privacy.count("SELECT count(*) FROM order_draft")).isZero();
    assertThat(
            privacy
                .owner()
                .sql("SELECT last_value FROM order_number_seq")
                .query(Long.class)
                .single())
        .isGreaterThanOrEqualTo(500_000L);
    assertThat(serviceSuspended()).isFalse();
    assertThat(privacy.app.get(RestoreMarkerStore.class).read().marker()).isEmpty();
    assertThat(privacy.app.get(ServiceFlag.class).isSuspended()).isFalse();
    assertThat(
            privacy.count(
                "SELECT count(*) FROM operation_entry WHERE operation_kind = 'system.restored'"))
        .isEqualTo(1);
    assertThat(Files.exists(privacy.ledgerDirectory.resolve("restore-marker.json"))).isFalse();
  }

  @Test
  @DisplayName("確かめ (f): 写真のファイルが足りなければ警告するが、止めない（写真は控えに入らない）")
  void missingPhotoFilesWarnButDoNotStop() {
    privacy
        .owner()
        .sql(
            "INSERT INTO product_photo (photo_id, format, stored_at)"
                + " VALUES ('0123456789abcdef0123456789abcdef', 'jpeg', now())")
        .update();
    marker(RestoreMarker.REDOING, 0, "bouquet-x.dump");

    var report = privacy.app.get(PrivacyProtection.class).redoAfterRestore();

    assertThat(report.succeeded()).isTrue();
    assertThat(report.warnings()).anyMatch(text -> text.contains("写真のファイルが 1 枚"));
    assertThat(serviceSuspended()).isFalse();
    privacy.owner().sql("DELETE FROM product_photo").update();
  }

  @Test
  @DisplayName("確かめ中の求めは確かめ直して終え、行わなかった求めの得意先は使える状態にする。何度行っても同じ")
  void resumesCheckingAndRestoresDeclined() {
    var checking = privacy.customer();
    var declined = privacy.customer();
    request(checking, ErasureProgress.CHECKING);
    request(declined, ErasureProgress.DECLINED);
    privacy
        .owner()
        .sql("UPDATE customer SET is_active = false WHERE customer_id = '" + declined + "'")
        .update();

    var first = privacy.app.get(ErasureService.class).redoAll();
    var second = privacy.app.get(ErasureService.class).redoAll();

    assertThat(first.failed()).as(first.toString()).isZero();
    assertThat(first.resumed()).as(first.toString()).isEqualTo(1);
    assertThat(first.restored()).as(first.toString()).isEqualTo(1);
    assertThat(second.failed()).isZero();
    assertThat(second.restored()).isZero();
    assertThat(
            privacy.count(
                "SELECT count(*) FROM customer WHERE customer_id = '"
                    + declined
                    + "' AND is_active AND anonymized_at IS NULL"))
        .isEqualTo(1);
    assertThat(privacy.count("SELECT count(*) FROM customer WHERE anonymized_at IS NOT NULL"))
        .isEqualTo(1);
    privacy.assertNoLeak();
  }

  @Test
  @DisplayName("確かめ (b) から (e) を 1 つずつ失敗させる: 休止は終わらず、印は redoing のまま、結果は失敗")
  void eachFailedCheckKeepsTheServiceSuspended() {
    for (var which :
        List.of(
            RestoreChecks.COUNTS,
            RestoreChecks.RECONCILIATION,
            RestoreChecks.PERSONAL_INFO,
            RestoreChecks.CHECKING)) {
      prepare();
      marker(RestoreMarker.REDOING, 0, "bouquet-x.dump");

      var report = redoWith(failing(which)).run();

      assertThat(report.succeeded()).as(which).isFalse();
      assertThat(report.failedChecks()).as(which).singleElement().asString().startsWith(which);
      assertThat(serviceSuspended()).as(which).isTrue();
      assertThat(privacy.app.get(ServiceFlag.class).isSuspended()).as(which).isTrue();
      assertThat(privacy.app.get(RestoreMarkerStore.class).read().marker())
          .as(which)
          .hasValueSatisfying(found -> assertThat(found.stage()).isEqualTo(RestoreMarker.REDOING));
    }
  }

  @Test
  @DisplayName("(b) 控えの一覧の件数と合わなければ失敗する（実際の確かめ）。一覧のない控えは省く")
  void countsAreComparedWithTheManifest() throws IOException {
    privacy.order("O000002", privacy.customer(), "accepted", LocalDate.of(2026, 12, 21));
    Files.createDirectories(privacy.backupDirectory());
    var name = "bouquet-20261226-020000.dump";
    Files.writeString(privacy.backupDirectory().resolve(name), "x");
    var wrong =
        new BackupManifest(
            name,
            "daily",
            "2026-12-25T17:00:00Z",
            "2026-12-26",
            "v",
            8,
            5,
            0,
            0,
            0,
            0,
            "sha256:" + "0".repeat(64),
            1);
    Files.writeString(privacy.backupDirectory().resolve(name + ".json"), wrong.toJson());
    marker(RestoreMarker.REDOING, 0, name);

    var report = privacy.app.get(PrivacyProtection.class).redoAfterRestore();

    assertThat(report.succeeded()).isFalse();
    assertThat(report.failedChecks()).singleElement().asString().startsWith(RestoreChecks.COUNTS);

    var right =
        new BackupManifest(
            name,
            "daily",
            "2026-12-25T17:00:00Z",
            "2026-12-26",
            "v",
            8,
            1,
            0,
            0,
            0,
            0,
            "sha256:" + "0".repeat(64),
            1);
    Files.writeString(privacy.backupDirectory().resolve(name + ".json"), right.toJson());
    assertThat(privacy.app.get(PrivacyProtection.class).redoAfterRestore().succeeded()).isTrue();

    marker(RestoreMarker.REDOING, 0, "bouquet-20250101-000000.dump");
    assertThat(privacy.app.get(PrivacyProtection.class).redoAfterRestore().succeeded())
        .as("一覧のない控え")
        .isTrue();
  }

  @Test
  @DisplayName("取り込みが終わっていない（restoring）なら、何も消し直さず、失敗として返す。印がなくても同じ")
  void doesNothingWhileRestoringOrWithoutMarker() {
    var customer = privacy.customer();
    request(customer, ErasureProgress.COMPLETED);

    assertThat(privacy.app.get(PrivacyProtection.class).redoAfterRestore().succeeded()).isFalse();

    marker(RestoreMarker.RESTORING, 0, "bouquet-x.dump");
    var report = privacy.app.get(PrivacyProtection.class).redoAfterRestore();

    assertThat(report.succeeded()).isFalse();
    assertThat(report.failedChecks()).containsExactly("restoring");
    assertThat(privacy.count("SELECT count(*) FROM customer WHERE anonymized_at IS NOT NULL"))
        .isZero();
    assertThat(Result.done(1).isDone()).isTrue();
  }
}
