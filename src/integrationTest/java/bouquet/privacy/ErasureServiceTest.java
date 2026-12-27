package bouquet.privacy;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.privacy.LedgerFaults.Fault;
import bouquet.privacy.calculation.ErasureProgress;
import bouquet.shared.Refusal;
import bouquet.shared.Result;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u8")
@DisplayName("個人情報を消す求めの手順（BR46.1 から BR46.6、BR47.2、BR52.1。AC9.2.2、AC9.2.3）")
class ErasureServiceTest {
  private static PrivacyCase privacy;
  private static ErasureService service;
  private static ErasureLedger ledger;

  private String customer;

  @BeforeAll
  static void start() {
    privacy = new PrivacyCase();
    service = privacy.app.get(ErasureService.class);
    ledger = privacy.app.get(ErasureLedger.class);
  }

  @AfterAll
  static void stop() {
    privacy.close();
  }

  @BeforeEach
  void prepare() {
    privacy.clear();
    customer = privacy.customer();
  }

  @AfterEach
  void noLeak() {
    privacy.assertNoLeak();
  }

  private ErasureOutcome done(Result<ErasureOutcome> result) {
    assertThat(result).isInstanceOf(Result.Done.class);
    return ((Result.Done<ErasureOutcome>) result).value();
  }

  private String refusedReason(Result<ErasureOutcome> result) {
    assertThat(result).isInstanceOf(Result.Refused.class);
    return ((Result.Refused<ErasureOutcome>) result).refusal().reason();
  }

  private int version() {
    return privacy.count("SELECT version FROM customer WHERE customer_id = '" + customer + "'");
  }

  private ErasureLedger.Request onlyRequest() {
    var all = ledger.scan();
    assertThat(all).hasSize(1);
    return all.getFirst();
  }

  private void fullCustomer() {
    privacy.order("O000001", customer, "shipped", PrivacyCase.TODAY.minusDays(3));
    privacy.order("O000002", customer, "cancelled", PrivacyCase.TODAY.plusDays(5));
    privacy.entry("E0000001", "O000001", customer);
    privacy.entry("E0000002", "O000002", customer);
    privacy.draft(customer);
    privacy.session(customer);
  }

  @Test
  @DisplayName("出荷前がなければ、得意先、全受注、操作の記録、下書き、ログインの状態を 1 つの取引で消し、完了を記録する")
  void erasesEverything() {
    fullCustomer();
    var before = version();

    var outcome = done(service.erase(PrivacyCase.STAFF, customer, before));

    assertThat(outcome.result()).isEqualTo(ErasureOutcome.Kind.COMPLETED);
    assertThat(outcome.erasedOrderCount()).isEqualTo(2);
    assertThat(
            privacy.count(
                "SELECT count(*) FROM customer WHERE customer_id = '"
                    + customer
                    + "' AND anonymized_at IS NOT NULL AND name IS NULL AND email IS NULL"
                    + " AND password_proof IS NULL AND NOT is_active"))
        .isEqualTo(1);
    assertThat(
            privacy.count(
                "SELECT count(*) FROM shop_order WHERE anonymized_at IS NOT NULL"
                    + " AND recipient_name IS NULL AND recipient_address IS NULL"
                    + " AND recipient_phone IS NULL AND sender_name IS NULL AND message IS NULL"))
        .isEqualTo(2);
    assertThat(
            privacy.count(
                "SELECT count(*) FROM operation_entry WHERE personal_content IS NOT NULL"))
        .isZero();
    assertThat(privacy.count("SELECT count(*) FROM order_draft")).isZero();
    assertThat(privacy.count("SELECT count(*) FROM customer_session")).isZero();
    assertThat(
            privacy.count(
                "SELECT count(*) FROM operation_entry WHERE operation_kind = 'customer.erasure-completed'"
                    + " AND customer_id = '"
                    + customer
                    + "' AND actor_kind = 'staff' AND staff_id = 'staff01'"
                    + " AND personal_content IS NULL AND content NOT LIKE '%得意先 %'"))
        .isEqualTo(1);
    assertThat(onlyRequest().reading().progress()).isEqualTo(ErasureProgress.COMPLETED);
    assertThat(onlyRequest().reading().customerId()).isEqualTo(customer);
  }

  @Test
  @DisplayName("出荷前の受注があれば、何も消さず、得意先を使える状態に戻し（版は 1 進む）、注文番号と状態を返し、declined を記録する")
  void declinesWhenUnshippedOrdersExist() {
    fullCustomer();
    privacy.order("O000003", customer, "accepted", PrivacyCase.TODAY.plusDays(2));
    privacy.order("O000004", customer, "bundled", PrivacyCase.TODAY.plusDays(1));
    var before = version();

    var outcome = done(service.erase(PrivacyCase.STAFF, customer, before));

    assertThat(outcome.result()).isEqualTo(ErasureOutcome.Kind.DECLINED);
    assertThat(outcome.unshippedOrders())
        .extracting("orderNumber", "status")
        .containsExactly(
            org.assertj.core.groups.Tuple.tuple("O000003", "accepted"),
            org.assertj.core.groups.Tuple.tuple("O000004", "bundled"));
    assertThat(privacy.count("SELECT count(*) FROM shop_order WHERE recipient_name IS NOT NULL"))
        .isEqualTo(4);
    assertThat(
            privacy.count(
                "SELECT count(*) FROM customer WHERE customer_id = '"
                    + customer
                    + "' AND is_active AND anonymized_at IS NULL AND name IS NOT NULL"))
        .isEqualTo(1);
    assertThat(version()).isEqualTo(before + 1);
    assertThat(privacy.count("SELECT count(*) FROM order_draft")).isEqualTo(1);
    assertThat(
            privacy.count(
                "SELECT count(*) FROM operation_entry WHERE operation_kind = 'customer.erasure-declined'"))
        .isEqualTo(1);
    var reading = onlyRequest().reading();
    assertThat(reading.progress()).isEqualTo(ErasureProgress.DECLINED);
    assertThat(reading.reason()).isEqualTo("unshipped");
  }

  @Test
  @DisplayName("消した後にもう一度求めると already-erased で、何も変わらない。ない番号は not-found")
  void alreadyErasedAndNotFound() {
    done(service.erase(PrivacyCase.STAFF, customer, version()));
    var before = ledger.scan().size();

    var again = done(service.erase(PrivacyCase.STAFF, customer, null));

    assertThat(again.result()).isEqualTo(ErasureOutcome.Kind.ALREADY_ERASED);
    assertThat(ledger.scan()).hasSize(before);
    assertThat(refusedReason(service.erase(PrivacyCase.STAFF, "f".repeat(32), null)))
        .isEqualTo(Refusal.NOT_FOUND);
  }

  @Test
  @DisplayName("得意先の版が小窓を開いたときと違えば changed-by-other で断り、何も記録しない。版なし（もう一度行う）は比べない")
  void versionCheck() {
    var stale = version() - 1;
    assertThat(stale).isLessThan(version());

    assertThat(refusedReason(service.erase(PrivacyCase.STAFF, customer, stale)))
        .isEqualTo(Refusal.CHANGED_BY_OTHER);
    assertThat(ledger.scan()).isEmpty();
    assertThat(done(service.erase(PrivacyCase.STAFF, customer, null)).result())
        .isEqualTo(ErasureOutcome.Kind.COMPLETED);
  }

  @Test
  @DisplayName("受注が上限（1,000 件）を超える得意先は、記録も止めもせず too-many-orders で断る。ちょうど 1,000 件は行える")
  void tooManyOrders() {
    privacy
        .owner()
        .sql(
            """
            INSERT INTO shop_order (order_number, customer_id, submission_key, product_code,
                product_name, price, delivery_date, ship_date, recipient_name, recipient_address,
                recipient_phone, sender_name, message, status, ordered_at)
            SELECT 'O' || lpad(n::text, 6, '0'), :customer, 'k' || n, 'PR1', '花束', 3300,
                   DATE '2026-12-30', DATE '2026-12-29', '届け先', '東京都 1-1', '0312345678',
                   '贈り主', 'おめでとう', 'cancelled', now()
              FROM generate_series(1, :count) AS n
            """)
        .param("customer", customer)
        .param("count", 1_001)
        .update();

    assertThat(refusedReason(service.erase(PrivacyCase.STAFF, customer, null)))
        .isEqualTo("too-many-orders");
    assertThat(ledger.scan()).isEmpty();
    assertThat(privacy.count("SELECT count(*) FROM customer WHERE is_active")).isEqualTo(1);

    privacy.owner().sql("DELETE FROM shop_order WHERE order_number = 'O001001'").update();
    var outcome = done(service.erase(PrivacyCase.STAFF, customer, null));

    assertThat(outcome.result()).isEqualTo(ErasureOutcome.Kind.COMPLETED);
    assertThat(outcome.erasedOrderCount()).isEqualTo(1_000);
  }

  @Test
  @DisplayName("求めを記録できなければ、何も行わず「求めを記録できない」で断る。得意先は使える状態のまま")
  void ledgerUnavailable() {
    fullCustomer();
    privacy.faults.inject(Fault.FORCE);

    assertThat(refusedReason(service.erase(PrivacyCase.STAFF, customer, null)))
        .isEqualTo("ledger-unavailable");

    privacy.faults.clear();
    assertThat(privacy.count("SELECT count(*) FROM customer WHERE is_active AND name IS NOT NULL"))
        .isEqualTo(1);
    assertThat(privacy.count("SELECT count(*) FROM shop_order WHERE recipient_name IS NOT NULL"))
        .isEqualTo(2);
    assertThat(ledger.scan()).isEmpty();
  }

  @Test
  @DisplayName("実行するを書けなければ interrupted。得意先は使えないまま、求めは確かめ中で残り、何も消えない")
  void executingWriteFails() {
    fullCustomer();
    privacy.faults.injectAfter(1, Fault.FORCE);

    var outcome = done(service.erase(PrivacyCase.STAFF, customer, null));

    privacy.faults.clear();
    assertThat(outcome.result()).isEqualTo(ErasureOutcome.Kind.INTERRUPTED);
    assertThat(onlyRequest().reading().progress()).isEqualTo(ErasureProgress.CHECKING);
    assertThat(
            privacy.count("SELECT count(*) FROM customer WHERE NOT is_active AND name IS NOT NULL"))
        .isEqualTo(1);
    assertThat(privacy.count("SELECT count(*) FROM shop_order WHERE recipient_name IS NOT NULL"))
        .isEqualTo(2);
  }

  @Test
  @DisplayName("終わっていない「実行する」の求めの続きは、出荷前の受注があっても確かめ直さず、消して完了にする（BR46.3）")
  void executingRequestContinuesWithoutRecheck() {
    privacy.order("O000001", customer, "accepted", PrivacyCase.TODAY.plusDays(2));
    privacy.entry("E0000001", "O000001", customer);
    var requestId = ErasureLedger.newRequestId();
    var at = Instant.parse(PrivacyCase.NOW);
    ledger.write(
        requestId, customer, ErasureProgress.CHECKING, PrivacyCase.TODAY, at, Optional.empty());
    ledger.write(
        requestId, customer, ErasureProgress.EXECUTING, PrivacyCase.TODAY, at, Optional.empty());

    var outcome = done(service.erase(PrivacyCase.STAFF, customer, null));

    assertThat(outcome.result()).isEqualTo(ErasureOutcome.Kind.COMPLETED);
    assertThat(ledger.scan()).hasSize(1);
    assertThat(ledger.read(requestId).progress()).isEqualTo(ErasureProgress.COMPLETED);
    assertThat(privacy.count("SELECT count(*) FROM shop_order WHERE recipient_name IS NOT NULL"))
        .isZero();
  }

  @Test
  @DisplayName("取引が確定した後で完了を書く前に止まった続きは、何も変えず完了を書いて終える")
  void anonymizedButNotCompleted() {
    done(service.erase(PrivacyCase.STAFF, customer, null));
    var requestId = onlyRequest().requestId();
    // 完了の行だけを消して、止まった状態を作る。
    var file = privacy.ledgerDirectory.resolve("erasure").resolve(requestId + ".jsonl");
    var lines = readLines(file);
    writeLines(file, lines.subList(0, 2));
    assertThat(ledger.read(requestId).progress()).isEqualTo(ErasureProgress.EXECUTING);

    var outcome = done(service.erase(PrivacyCase.STAFF, customer, null));

    assertThat(outcome.result()).isEqualTo(ErasureOutcome.Kind.ALREADY_ERASED);
    assertThat(ledger.read(requestId).progress()).isEqualTo(ErasureProgress.COMPLETED);
  }

  @Test
  @DisplayName("確定の途中の注文で得意先を止められなければ（10 秒）、得意先は使える状態のまま declined（suspend-timeout）で、続きでは実行されない")
  void suspendTimeout() throws Exception {
    fullCustomer();
    try (var connection = privacy.database.ownerDataSource().getConnection()) {
      connection.setAutoCommit(false);
      try (var statement = connection.createStatement()) {
        statement.execute(
            "SELECT 1 FROM customer WHERE customer_id = '" + customer + "' FOR UPDATE");
        var outcome = done(service.erase(PrivacyCase.STAFF, customer, null));
        connection.rollback();

        assertThat(outcome.result()).isEqualTo(ErasureOutcome.Kind.DECLINED);
        assertThat(outcome.unshippedOrders()).isEmpty();
      }
    }

    var reading = onlyRequest().reading();
    assertThat(reading.progress()).isEqualTo(ErasureProgress.DECLINED);
    assertThat(reading.reason()).isEqualTo("suspend-timeout");
    assertThat(privacy.count("SELECT count(*) FROM customer WHERE is_active AND name IS NOT NULL"))
        .isEqualTo(1);
    assertThat(privacy.count("SELECT count(*) FROM shop_order WHERE recipient_name IS NOT NULL"))
        .isEqualTo(2);
  }

  @Test
  @DisplayName("個人情報を持つ項目の一覧にない列に、個人情報らしい名前の列が増えれば失敗する（BR52.1）")
  void personalInfoListCoversEveryPersonalColumn() {
    var known =
        java.util.Set.of(
            "customer.name",
            "customer.email",
            "customer.password_proof",
            "shop_order.recipient_name",
            "shop_order.recipient_address",
            "shop_order.recipient_phone",
            "shop_order.sender_name",
            "shop_order.message",
            "order_draft.recipient_name",
            "order_draft.recipient_address",
            "order_draft.recipient_phone",
            "order_draft.sender_name",
            "order_draft.message",
            "operation_entry.personal_content",
            // 個人情報ではない（社内の人の氏名、品名、表示の名前）。一覧の注記のとおり対象に含めない。
            "staff_member.name",
            "supplier.name",
            "supplier.contact",
            "item.name",
            "product.name",
            "shop_order.product_name",
            "purchase_order.supplier_name",
            "purchase_order.supplier_contact",
            "staff_member.password_proof",
            "shop_contact.contact_key",
            "shop_contact.phone_number",
            // 得意先のメールアドレスの要約。消すとき、ログインの試行の数え直し（reset）で消える。
            "customer_login_attempt.email_digest");
    var columns =
        privacy
            .owner()
            .sql(
                """
                SELECT table_name || '.' || column_name FROM information_schema.columns
                 WHERE table_schema = 'public'
                   AND column_name ~ '(name|address|phone|email|mail|message|password|personal|sender|recipient|contact)'
                """)
            .query(String.class)
            .list();

    assertThat(columns)
        .as("個人情報らしい列は、機能の設計の一覧に足して、消すことのテストを足してから、ここに足す")
        .allSatisfy(column ->
            assertThat(known).contains(column.replace("shop_order_material", "shop_order")));
  }

  @Test
  @DisplayName("一覧の項目は、期限の消去でも求めでも消える（受注の 5 つ、操作の記録、下書き。得意先と下書きは求めだけ）")
  void everyListedItemIsErased() {
    var expired = PrivacyCase.TODAY.minusYears(2);
    privacy.order("O000010", customer, "shipped", expired);
    privacy.entry("E0000010", "O000010", customer);
    privacy.app.get(Retention.class).run(PrivacyCase.TODAY);
    assertThat(
            privacy.count(
                "SELECT count(*) FROM shop_order WHERE order_number = 'O000010'"
                    + " AND recipient_name IS NULL AND recipient_address IS NULL"
                    + " AND recipient_phone IS NULL AND sender_name IS NULL AND message IS NULL"))
        .isEqualTo(1);
    assertThat(
            privacy.count(
                "SELECT count(*) FROM operation_entry WHERE personal_content IS NOT NULL"))
        .isZero();

    fullCustomer();
    done(service.erase(PrivacyCase.STAFF, customer, null));

    assertThat(privacy.count("SELECT count(*) FROM shop_order WHERE recipient_name IS NOT NULL"))
        .isZero();
    assertThat(privacy.count("SELECT count(*) FROM order_draft")).isZero();
    assertThat(privacy.count("SELECT count(*) FROM customer WHERE name IS NOT NULL")).isZero();
  }

  private static List<String> readLines(java.nio.file.Path file) {
    try {
      return java.nio.file.Files.readAllLines(file);
    } catch (java.io.IOException e) {
      throw new IllegalStateException(e);
    }
  }

  private static void writeLines(java.nio.file.Path file, List<String> lines) {
    try {
      java.nio.file.Files.writeString(file, String.join("\n", lines) + "\n");
    } catch (java.io.IOException e) {
      throw new IllegalStateException(e);
    }
  }
}
