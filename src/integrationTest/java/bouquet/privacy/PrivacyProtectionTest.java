package bouquet.privacy;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.shared.Actor;
import bouquet.shared.Refusal;
import bouquet.shared.Result;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u8")
@DisplayName("個人情報の公開の入口（BR46.1、BR52.2。NFR3.44、NFR3.45、NFR7.47）")
class PrivacyProtectionTest {
  private static PrivacyCase privacy;
  private static PrivacyProtection protection;
  private static TestApp recording;
  private static final List<String> QUERIES = new ArrayList<>();

  private String customer;

  @BeforeAll
  static void start() {
    privacy = new PrivacyCase();
    protection = privacy.app.get(PrivacyProtection.class);
    recording =
        TestApp.recordingQueries(privacy.database.app(), new TestClock(PrivacyCase.NOW), QUERIES);
  }

  @AfterAll
  static void stop() {
    recording.close();
    privacy.close();
  }

  @BeforeEach
  void prepare() {
    privacy.clear();
    customer = privacy.customer();
    QUERIES.clear();
  }

  @AfterEach
  void noLeak() {
    privacy.assertNoLeak();
  }

  private static String reason(Result<?> result) {
    assertThat(result).isInstanceOf(Result.Refused.class);
    return ((Result.Refused<?>) result).refusal().reason();
  }

  @Test
  @DisplayName("公開の 4 つの入口は、得意先のログインの状態では全部拒まれ、保存場所に何も問い合わせない")
  void customersAreRefusedBeforeAnyWork() {
    var actor = Actor.customer(customer);
    var recorded = recording.get(PrivacyProtection.class);
    QUERIES.clear();

    assertThat(reason(recorded.previewErasure(actor, customer))).isEqualTo(Refusal.NOT_LOGGED_IN);
    assertThat(reason(recorded.requestErasure(actor, customer, 1)))
        .isEqualTo(Refusal.NOT_LOGGED_IN);
    assertThat(reason(recorded.listStalledRequests(actor))).isEqualTo(Refusal.NOT_LOGGED_IN);
    assertThat(reason(recorded.resumeErasureOfCustomer(actor, customer)))
        .isEqualTo(Refusal.NOT_LOGGED_IN);

    assertThat(QUERIES).isEmpty();
    assertThat(privacy.count("SELECT count(*) FROM customer WHERE is_active AND name IS NOT NULL"))
        .isEqualTo(1);
    assertThat(privacy.app.get(ErasureLedger.class).scan()).isEmpty();
  }

  @Test
  @DisplayName("役割にかかわらず担当者は使える（管理者だけにしない）。小窓の中身は、件数、出荷前の受注、途中の求め、消去済みか")
  void staffCanPreviewAndRequest() {
    privacy.order("O000001", customer, "shipped", PrivacyCase.TODAY.minusDays(3));
    privacy.order("O000002", customer, "accepted", PrivacyCase.TODAY.plusDays(3));

    var preview = protection.previewErasure(PrivacyCase.STAFF, customer);

    assertThat(preview).isInstanceOf(Result.Done.class);
    var content = ((Result.Done<ErasurePreview>) preview).value();
    assertThat(content.customerId()).isEqualTo(customer);
    assertThat(content.orderCount()).isEqualTo(2);
    assertThat(content.unshippedOrders()).hasSize(1);
    assertThat(content.inProgress()).isEqualTo(ErasurePreview.InProgress.NONE);
    assertThat(content.alreadyErased()).isFalse();
    assertThat(privacy.app.get(ErasureLedger.class).scan()).as("見るだけで記録しない").isEmpty();

    privacy
        .owner()
        .sql("UPDATE shop_order SET status = 'cancelled' WHERE order_number = 'O000002'")
        .update();
    var version =
        privacy.count("SELECT version FROM customer WHERE customer_id = '" + customer + "'");
    var outcome = protection.requestErasure(Actor.staff("staff01", true), customer, version);

    assertThat(outcome).isInstanceOf(Result.Done.class);
    assertThat(((Result.Done<ErasureOutcome>) outcome).value().result())
        .isEqualTo(ErasureOutcome.Kind.COMPLETED);
    var after =
        ((Result.Done<ErasurePreview>) protection.previewErasure(PrivacyCase.STAFF, customer))
            .value();
    assertThat(after.alreadyErased()).isTrue();
  }

  @Test
  @DisplayName("止まった求めの一覧と続きは、担当者が使える。一覧は得意先の番号と日だけ")
  void staffCanListAndResume() {
    var request = ErasureLedger.newRequestId();
    privacy
        .app
        .get(ErasureLedger.class)
        .write(
            request,
            customer,
            bouquet.privacy.calculation.ErasureProgress.CHECKING,
            PrivacyCase.TODAY,
            java.time.Instant.parse(PrivacyCase.NOW),
            java.util.Optional.empty());

    var listed = protection.listStalledRequests(PrivacyCase.STAFF);

    assertThat(listed).isInstanceOf(Result.Done.class);
    assertThat(((Result.Done<List<StalledErasureRow>>) listed).value())
        .containsExactly(new StalledErasureRow(customer, PrivacyCase.TODAY));
    var resumed = protection.resumeErasureOfCustomer(PrivacyCase.STAFF, customer);
    assertThat(((Result.Done<ErasureOutcome>) resumed).value().result())
        .isEqualTo(ErasureOutcome.Kind.COMPLETED);
  }

  @Test
  @DisplayName("専用の入口（止まった求めの続き、期限の消去）は、権限の確かめなしに、仕組みの側から動かせる")
  void dedicatedEntriesWork() {
    var old = PrivacyCase.TODAY.minusYears(2);
    privacy.order("O000001", customer, "shipped", old);

    var counts = protection.runRetention();

    assertThat(counts.orders()).isEqualTo(1);
    assertThat(protection.resumeStalledRequests().attempted()).isZero();
  }
}
