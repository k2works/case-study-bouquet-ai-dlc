package bouquet.privacy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bouquet.privacy.ErasureProbe.Point;
import bouquet.privacy.FailingStore.After;
import bouquet.privacy.FailingStore.How;
import bouquet.privacy.calculation.ErasureProgress;
import bouquet.shared.Actor;
import bouquet.shared.Result;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

@Tag("u8")
@DisplayName("消す取引の全部かゼロと、止まった所からの続き（BR46.3、BR47.3。P1 から P6。NFR7.41、NFR7.42、NFR7.45）")
class ErasureResumeTest {
  private static PrivacyCase privacy;
  private static FailingStore store;
  private static ErasureLedger ledger;

  private String customer;

  @BeforeAll
  static void start() {
    privacy = new PrivacyCase();
    store = new FailingStore(privacy);
    ledger = privacy.app.get(ErasureLedger.class);
  }

  @AfterAll
  static void stop() {
    privacy.close();
  }

  @BeforeEach
  void prepare() {
    privacy.clear();
    store.stopFailing();
    customer = privacy.customer();
  }

  @AfterEach
  void noLeak() {
    privacy.assertNoLeak();
  }

  private ErasureService service(ErasureProbe probe) {
    return new ErasureService(
        store,
        ledger,
        privacy.app.get(ErasureGate.class),
        privacy.app.get(ErasureQueue.class),
        probe,
        privacy.app.get(Clock.class));
  }

  private ErasureService service() {
    return service(new ErasureProbe());
  }

  private void fullCustomer() {
    privacy.order("O000001", customer, "shipped", PrivacyCase.TODAY.minusDays(3));
    privacy.order("O000002", customer, "cancelled", PrivacyCase.TODAY.plusDays(5));
    privacy.entry("E0000001", "O000001", customer);
    privacy.entry("E0000002", "O000002", customer);
    privacy.draft(customer);
    privacy.session(customer);
  }

  /** 5 つの表の、この得意先に関わる全行を、主キーの順に文字にする。 */
  private List<String> snapshot() {
    return privacy
        .owner()
        .sql(
            """
            SELECT 'customer ' || to_jsonb(t)::text FROM customer t WHERE customer_id = :c
            UNION ALL
            SELECT 'order ' || to_jsonb(t)::text FROM shop_order t WHERE customer_id = :c
            UNION ALL
            SELECT 'entry ' || to_jsonb(t)::text FROM operation_entry t
             WHERE customer_id = :c OR order_number IN
               (SELECT order_number FROM shop_order WHERE customer_id = :c)
            UNION ALL
            SELECT 'draft ' || to_jsonb(t)::text FROM order_draft t WHERE customer_id = :c
            UNION ALL
            SELECT 'session ' || to_jsonb(t)::text FROM customer_session t WHERE customer_id = :c
            ORDER BY 1
            """)
        .param("c", customer)
        .query(String.class)
        .list();
  }

  private Result<ErasureOutcome> erase(ErasureService service) {
    return service.erase(PrivacyCase.STAFF, customer, null);
  }

  private static ErasureOutcome value(Result<ErasureOutcome> result) {
    assertThat(result).isInstanceOf(Result.Done.class);
    return ((Result.Done<ErasureOutcome>) result).value();
  }

  /** 実行するまで進めて、得意先を止めた状態にする（取引の前）。 */
  private String stopBeforeTransaction() {
    var requestId = ErasureLedger.newRequestId();
    var at = java.time.Instant.parse(PrivacyCase.NOW);
    var day = PrivacyCase.TODAY;
    ledger.write(requestId, customer, ErasureProgress.CHECKING, day, at, Optional.empty());
    store.suspendCustomer(customer);
    ledger.write(requestId, customer, ErasureProgress.EXECUTING, day, at, Optional.empty());
    return requestId;
  }

  @ParameterizedTest(name = "{0} の後に失敗しても、5 つの表は全行が前と同じで、再実行が成功する")
  @EnumSource(
      value = After.class,
      names = {"CUSTOMER", "ORDERS", "ENTRIES", "DRAFT", "APPEND"})
  @DisplayName("取引の中の失敗（例外）は、全部を元に戻す")
  void thrownFailureRollsEverythingBack(After point) {
    fullCustomer();
    var requestId = stopBeforeTransaction();
    var before = snapshot();
    store.failAfter(point, How.THROW);

    var outcome = value(erase(service()));

    assertThat(outcome.result()).isEqualTo(ErasureOutcome.Kind.INTERRUPTED);
    assertThat(snapshot()).isEqualTo(before);
    assertThat(ledger.read(requestId).progress()).isEqualTo(ErasureProgress.EXECUTING);

    store.stopFailing();
    assertThat(value(erase(service())).result()).isEqualTo(ErasureOutcome.Kind.COMPLETED);
    assertThat(ledger.read(requestId).progress()).isEqualTo(ErasureProgress.COMPLETED);
  }

  @ParameterizedTest(name = "{0} の後に接続が切れても、全行が前と同じで、再実行が成功する")
  @EnumSource(
      value = After.class,
      names = {"CUSTOMER", "ORDERS", "APPEND"})
  @DisplayName("取引の中で接続を切られても、全部を元に戻す")
  void terminatedConnectionRollsEverythingBack(After point) {
    fullCustomer();
    stopBeforeTransaction();
    var before = snapshot();
    store.failAfter(point, How.TERMINATE);

    var outcome = value(erase(service()));

    assertThat(outcome.result()).isEqualTo(ErasureOutcome.Kind.INTERRUPTED);
    assertThat(snapshot()).isEqualTo(before);
    store.stopFailing();
    assertThat(value(erase(service())).result()).isEqualTo(ErasureOutcome.Kind.COMPLETED);
  }

  @Test
  @DisplayName("受注の更新の途中の制約違反（文の失敗）も、全部を元に戻す。直った後の再実行が成功する")
  void constraintViolationRollsEverythingBack() {
    fullCustomer();
    var requestId = stopBeforeTransaction();
    var before = snapshot();
    privacy
        .owner()
        .sql(
            """
            CREATE FUNCTION inject_failure() RETURNS trigger LANGUAGE plpgsql AS $$
            BEGIN
              IF NEW.order_number = 'O000002' THEN
                RAISE EXCEPTION 'injected constraint failure';
              END IF;
              RETURN NEW;
            END $$;
            CREATE TRIGGER inject BEFORE UPDATE ON shop_order
              FOR EACH ROW EXECUTE FUNCTION inject_failure();
            """)
        .update();
    try {
      var outcome = value(erase(service()));

      assertThat(outcome.result()).isEqualTo(ErasureOutcome.Kind.INTERRUPTED);
      assertThat(snapshot()).isEqualTo(before);
      assertThat(ledger.read(requestId).progress()).isEqualTo(ErasureProgress.EXECUTING);
    } finally {
      privacy.owner().sql("DROP TRIGGER inject ON shop_order").update();
      privacy.owner().sql("DROP FUNCTION inject_failure()").update();
    }
    assertThat(value(erase(service())).result()).isEqualTo(ErasureOutcome.Kind.COMPLETED);
  }

  @Test
  @DisplayName("行の押さえを待ちきれない失敗（lock_timeout）は lock-timeout の拒みで、全部が前と同じ。求めは残る")
  void lockTimeoutRollsEverythingBack() throws Exception {
    fullCustomer();
    var requestId = stopBeforeTransaction();
    var before = snapshot();
    try (var connection = privacy.database.ownerDataSource().getConnection()) {
      connection.setAutoCommit(false);
      try (var statement = connection.createStatement()) {
        statement.execute("SELECT 1 FROM shop_order WHERE order_number = 'O000002' FOR UPDATE");
        var result = erase(service());
        connection.rollback();

        assertThat(result).isInstanceOf(Result.Refused.class);
        assertThat(((Result.Refused<ErasureOutcome>) result).refusal().reason())
            .isEqualTo("lock-timeout");
        assertThat(((Result.Refused<ErasureOutcome>) result).refusal().details()).isEqualTo("lock");
      }
    }
    assertThat(snapshot()).isEqualTo(before);
    assertThat(ledger.read(requestId).progress()).isEqualTo(ErasureProgress.EXECUTING);
    assertThat(value(erase(service())).result()).isEqualTo(ErasureOutcome.Kind.COMPLETED);
  }

  // ---- 止まる場所 P1 から P6 ----

  @ParameterizedTest(name = "{0} で処理が消えても、続き（もう一度行う）で同じ結果になる")
  @EnumSource(
      value = Point.class,
      names = {
        "P1_REQUEST_RECORDED",
        "P2_CUSTOMER_SUSPENDED",
        "P3_EXECUTING_WRITTEN",
        "P4_IN_TRANSACTION"
      })
  @DisplayName("取引の前と中で止まった続きは、消して完了にする。取引の中で止まったときは何も消えていない")
  void resumeAfterKillBeforeCommit(Point point) {
    fullCustomer();
    var expectedErased = 2;

    assertThatThrownBy(() -> erase(service(new KillPoint(point))))
        .isInstanceOf(KillPoint.KillError.class);

    assertThat(privacy.count("SELECT count(*) FROM shop_order WHERE recipient_name IS NOT NULL"))
        .isEqualTo(expectedErased);
    assertThat(ledger.scan()).hasSize(1);
    assertThat(ledger.scan().getFirst().reading().progress().isFinished()).isFalse();

    var outcome = value(service().resume(PrivacyCase.STAFF, customer));

    assertThat(outcome.result()).isEqualTo(ErasureOutcome.Kind.COMPLETED);
    assertThat(outcome.erasedOrderCount()).isEqualTo(expectedErased);
    assertThat(ledger.scan().getFirst().reading().progress()).isEqualTo(ErasureProgress.COMPLETED);
    assertThat(privacy.count("SELECT count(*) FROM shop_order WHERE recipient_name IS NOT NULL"))
        .isZero();
  }

  @Test
  @DisplayName("取引の確定後、完了を書く前に止まった続きは、何も変えず完了を書いて終える（すでに消してある）")
  void resumeAfterCommit() {
    fullCustomer();
    assertThatThrownBy(() -> erase(service(new KillPoint(Point.P5_COMMITTED))))
        .isInstanceOf(KillPoint.KillError.class);
    var erased = snapshot();
    assertThat(ledger.scan().getFirst().reading().progress()).isEqualTo(ErasureProgress.EXECUTING);

    var outcome = value(service().resume(PrivacyCase.STAFF, customer));

    assertThat(outcome.result()).isEqualTo(ErasureOutcome.Kind.ALREADY_ERASED);
    assertThat(snapshot()).isEqualTo(erased);
    assertThat(ledger.scan().getFirst().reading().progress()).isEqualTo(ErasureProgress.COMPLETED);
  }

  @Test
  @DisplayName("行わなかったを書いた直後に止まって得意先が使えないままのものは、続きが使える状態に戻す")
  void resumeAfterDeclinedWritten() {
    privacy.order("O000003", customer, "accepted", PrivacyCase.TODAY.plusDays(2));
    assertThatThrownBy(() -> erase(service(new KillPoint(Point.P6_DECLINED_WRITTEN))))
        .isInstanceOf(KillPoint.KillError.class);
    assertThat(privacy.count("SELECT count(*) FROM customer WHERE NOT is_active")).isEqualTo(1);
    assertThat(service().listStalled()).hasSize(1);

    var resumption = service().resumeStalled();

    assertThat(resumption.succeeded()).isEqualTo(1);
    assertThat(privacy.count("SELECT count(*) FROM customer WHERE is_active")).isEqualTo(1);
    assertThat(service().listStalled()).isEmpty();
    assertThat(privacy.count("SELECT count(*) FROM shop_order WHERE recipient_name IS NOT NULL"))
        .isEqualTo(1);
  }

  @Test
  @DisplayName("手で動かすときは、最後に書いてから 2 分以上たった求めだけを続ける（staleAfter。BR50.1）")
  void manualResumeSkipsRecentRequests() throws Exception {
    privacy.order("O000003", customer, "accepted", PrivacyCase.TODAY.plusDays(2));
    assertThatThrownBy(() -> erase(service(new KillPoint(Point.P6_DECLINED_WRITTEN))))
        .isInstanceOf(KillPoint.KillError.class);
    var staleAfter = java.time.Duration.ofMinutes(2);

    var recent = service().resumeStalled(staleAfter);

    assertThat(recent.attempted()).isZero();
    assertThat(service().listStalled()).hasSize(1);

    var file = ledgerFile();
    // 書いたばかりの求めの時刻は、試験の時計より後（本物の今）。
    java.nio.file.Files.setLastModifiedTime(
        file,
        java.nio.file.attribute.FileTime.from(
            java.time.Instant.parse(PrivacyCase.NOW).minus(java.time.Duration.ofMinutes(3))));

    var old = service().resumeStalled(staleAfter);

    assertThat(old.attempted()).isEqualTo(1);
    assertThat(old.succeeded()).isEqualTo(1);
    assertThat(service().listStalled()).isEmpty();
  }

  private java.nio.file.Path ledgerFile() throws java.io.IOException {
    try (var files = java.nio.file.Files.list(privacy.ledgerDirectory.resolve("erasure"))) {
      return files.filter(path -> path.toString().endsWith(".jsonl")).findFirst().orElseThrow();
    }
  }

  @ParameterizedTest(name = "{0} で止まった求めは、1 日 1 回の処理の続き（resumeStalledRequests）でも完了する")
  @EnumSource(
      value = Point.class,
      names = {
        "P1_REQUEST_RECORDED",
        "P2_CUSTOMER_SUSPENDED",
        "P3_EXECUTING_WRITTEN",
        "P4_IN_TRANSACTION",
        "P5_COMMITTED"
      })
  @DisplayName("続きの入口は 1 つにそろえる（もう一度行うと、続きの処理が同じ結果）")
  void resumeThroughTheStalledEntrance(Point point) {
    fullCustomer();
    assertThatThrownBy(() -> erase(service(new KillPoint(point))))
        .isInstanceOf(KillPoint.KillError.class);
    assertThat(service().listStalled())
        .extracting(StalledErasureRow::customerId)
        .containsExactly(customer);

    var resumption = service().resumeStalled();

    assertThat(resumption.attempted()).isEqualTo(1);
    assertThat(resumption.succeeded()).isEqualTo(1);
    assertThat(resumption.failed()).isZero();
    assertThat(service().listStalled()).isEmpty();
    assertThat(privacy.count("SELECT count(*) FROM customer WHERE anonymized_at IS NOT NULL"))
        .isEqualTo(1);
  }

  @Test
  @DisplayName("止まった求めの得意先は、終わるまで使えず、ログインの状態も終わっている")
  void stalledCustomerCannotLogIn() {
    fullCustomer();
    assertThatThrownBy(() -> erase(service(new KillPoint(Point.P2_CUSTOMER_SUSPENDED))))
        .isInstanceOf(KillPoint.KillError.class);

    assertThat(privacy.count("SELECT count(*) FROM customer WHERE NOT is_active")).isEqualTo(1);
    assertThat(privacy.count("SELECT count(*) FROM customer_session")).isZero();
  }

  @Test
  @DisplayName("続きに失敗した求めは残り、次の求めは続けて行う。古い求めから 1 件ずつ")
  void failedResumeKeepsTheRequestAndGoesOn() {
    var first = customer;
    privacy.order("O000001", first, "shipped", PrivacyCase.TODAY.minusDays(3));
    assertThatThrownBy(() -> erase(service(new KillPoint(Point.P2_CUSTOMER_SUSPENDED))))
        .isInstanceOf(KillPoint.KillError.class);
    customer = privacy.customer();
    privacy.order("O000002", customer, "shipped", PrivacyCase.TODAY.minusDays(3));
    assertThatThrownBy(() -> erase(service(new KillPoint(Point.P2_CUSTOMER_SUSPENDED))))
        .isInstanceOf(KillPoint.KillError.class);
    var second = customer;
    // 1 件目の続きだけを失敗させる（受注の更新で）。
    privacy
        .owner()
        .sql(
            """
            CREATE FUNCTION inject_failure() RETURNS trigger LANGUAGE plpgsql AS $$
            BEGIN
              IF NEW.order_number = 'O000001' THEN
                RAISE EXCEPTION 'injected failure';
              END IF;
              RETURN NEW;
            END $$;
            CREATE TRIGGER inject BEFORE UPDATE ON shop_order
              FOR EACH ROW EXECUTE FUNCTION inject_failure();
            """)
        .update();
    try {
      var resumption = service().resumeStalled();

      assertThat(resumption.attempted()).isEqualTo(2);
      assertThat(resumption.succeeded()).isEqualTo(1);
      assertThat(resumption.failed()).isEqualTo(1);
    } finally {
      privacy.owner().sql("DROP TRIGGER inject ON shop_order").update();
      privacy.owner().sql("DROP FUNCTION inject_failure()").update();
    }
    assertThat(service().listStalled())
        .extracting(StalledErasureRow::customerId)
        .containsExactly(first);
    assertThat(
            privacy.count(
                "SELECT count(*) FROM customer WHERE anonymized_at IS NOT NULL AND customer_id = '"
                    + second
                    + "'"))
        .isEqualTo(1);
  }

  @Test
  @DisplayName("止まった求めの一覧は、得意先の番号と求めた日だけを持つ。氏名を出さない。版は比べない")
  void stalledListHasNoNames() {
    fullCustomer();
    assertThatThrownBy(() -> erase(service(new KillPoint(Point.P3_EXECUTING_WRITTEN))))
        .isInstanceOf(KillPoint.KillError.class);

    var rows = service().listStalled();

    assertThat(rows).containsExactly(new StalledErasureRow(customer, PrivacyCase.TODAY));
    assertThat(StalledErasureRow.class.getRecordComponents())
        .extracting("name")
        .containsExactly("customerId", "requestedOn");
    assertThat(Actor.staff("staff01", false).isStaff()).isTrue();
  }

  @ParameterizedTest
  @ValueSource(ints = {1, 2, 3})
  @DisplayName("同じ続きを何度行っても結果は同じ")
  void resumeIsRepeatable(int times) {
    fullCustomer();
    assertThatThrownBy(() -> erase(service(new KillPoint(Point.P3_EXECUTING_WRITTEN))))
        .isInstanceOf(KillPoint.KillError.class);

    for (var i = 0; i < times; i++) {
      service().resumeStalled();
    }

    assertThat(privacy.count("SELECT count(*) FROM customer WHERE anonymized_at IS NOT NULL"))
        .isEqualTo(1);
    assertThat(ledger.scan()).hasSize(1);
    assertThat(
            privacy.count(
                "SELECT count(*) FROM operation_entry WHERE operation_kind = 'customer.erasure-completed'"))
        .isEqualTo(1);
  }
}
