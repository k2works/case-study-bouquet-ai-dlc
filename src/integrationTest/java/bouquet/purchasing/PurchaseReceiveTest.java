package bouquet.purchasing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bouquet.shared.Result;
import bouquet.testing.Together;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@Tag("u4")
@DisplayName("入荷の記録（US4.4、BR24、NFR3.18、NFR7.9、NFR7.10、NFR7.11）")
class PurchaseReceiveTest extends PurchaseCase {
  private static final LocalDate ARRIVAL = TODAY.plusDays(3);

  private static NewReceipt receipt(PurchaseOrder order, LocalDate date, int quantity, int key) {
    return new NewReceipt(order.purchaseNumber(), order.version(), date, quantity, key(key));
  }

  @Test
  @DisplayName("入荷を記録すると、入荷分と増減が 1 件ずつでき、期限が入荷日 + 品質維持可能日数になり、発注が入荷済みになり、入荷予定が外れる")
  void receives() {
    var order = recorded("BA001", 100, ARRIVAL, 1);

    var receipt = purchasing.receive(TANAKA, receipt(order, TODAY, 100, 21)).value();

    assertThat(receipt.lot().receivedQuantity()).isEqualTo(100);
    assertThat(receipt.lot().expiryDate()).isEqualTo(TODAY.plusDays(3));
    assertThat(receipt.lot().purchaseNumber()).isEqualTo("P000001");
    assertThat(receipt.order().status()).isEqualTo("received");
    assertThat(receipt.order().receivedDate()).isEqualTo(TODAY);
    assertThat(receipt.order().receivedQuantity()).isEqualTo(100);
    assertThat(receipt.order().lotId()).isEqualTo(receipt.lot().lotId());
    assertThat(receipt.order().receiveSubmissionKey()).isEqualTo(key(21));
    assertThat(receipt.order().version()).isEqualTo(2);
    assertThat(receipt.difference()).isEmpty();
    assertThat(count("stock_lot")).isEqualTo(1);
    assertThat(count("stock_change")).isEqualTo(1);
    assertThat(count("planned_arrival")).isZero();
    assertThat(operations().getLast().operationKind()).isEqualTo("purchase.received");
    assertThat(operations().getLast().staffId()).isEqualTo("tanaka");
  }

  @ParameterizedTest
  @CsvSource({"90,10 本少ない", "100,''", "130,30 本多い"})
  @DisplayName("予定と違う本数なら、差を返す")
  void returnsDifference(int quantity, String difference) {
    var order = recorded("BA001", 100, ARRIVAL, 1);

    assertThat(purchasing.receive(SATO, receipt(order, TODAY, quantity, 2)).value().difference())
        .isEqualTo(difference == null ? "" : difference);
  }

  @Test
  @DisplayName("入荷した日は、発注を記録した日以降、今日以前。本数は 1 以上 100000 以下。範囲外は何も変えない")
  void checksRanges() {
    var order = recorded("BA001", 100, ARRIVAL, 1);
    clock.set("2026-04-05T00:15:00Z");

    var tomorrow = purchasing.receive(SATO, receipt(order, LocalDate.of(2026, 4, 6), 100, 2));
    var beforeOrder = purchasing.receive(SATO, receipt(order, TODAY.minusDays(1), 100, 3));
    var zero = purchasing.receive(SATO, receipt(order, TODAY, 0, 4));
    var tooMany = purchasing.receive(SATO, receipt(order, TODAY, 100_001, 5));

    assertThat(messagesOf(tomorrow)).containsExactly("入荷した日は今日以前の日を入れてください。");
    assertThat(messagesOf(beforeOrder)).containsExactly("入荷した日は発注を記録した 4 月 1 日以降にしてください。");
    assertThat(fieldsOf(zero)).containsExactly("receivedQuantity");
    assertThat(fieldsOf(tooMany)).containsExactly("receivedQuantity");
    assertThat(orderStates()).containsExactly("P000001 pending");
    assertThat(count("stock_lot")).isZero();
    assertThat(purchasing.receive(SATO, receipt(order, TODAY, 100_000, 6)).isDone()).isTrue();
  }

  @Test
  @DisplayName("入荷予定日を過ぎた未入荷にも記録できる。入荷日は予定より遅くても早くてもよい")
  void receivesOverdue() {
    var order = recorded("BA001", 100, ARRIVAL, 1);
    clock.set("2026-04-10T00:15:00Z");

    assertThat(purchasing.receive(SATO, receipt(order, LocalDate.of(2026, 4, 10), 100, 2)).isDone())
        .isTrue();
  }

  @Test
  @DisplayName("記録した直後に期限切れになる遡った入荷日は、記録でき、案内の判定ができる")
  void expiredOnArrival() {
    var order = recorded("BA001", 100, ARRIVAL, 1);
    clock.set("2026-04-10T00:15:00Z");
    var back = LocalDate.of(2026, 4, 2);

    assertThat(purchasing.isExpiredOnArrival(order.itemCode(), back)).isTrue();
    assertThat(purchasing.isExpiredOnArrival(order.itemCode(), LocalDate.of(2026, 4, 9))).isFalse();
    assertThat(purchasing.receive(SATO, receipt(order, back, 100, 2)).isDone()).isTrue();
  }

  @Test
  @DisplayName("入荷済みの発注に別の番号で送ると「入荷済みです」と断り、取り消し済みは断る。何も増えない")
  void refusesReceivedAndCancelled() {
    var received = recorded("BA001", 100, ARRIVAL, 1);
    purchasing.receive(SATO, receipt(received, TODAY, 100, 2));
    var cancelled = recorded("KA001", 100, ARRIVAL, 3);
    purchasing.cancel(SATO, cancelled.purchaseNumber(), 1);

    var again =
        purchasing.receive(SATO, new NewReceipt(received.purchaseNumber(), 1, TODAY, 100, key(4)));
    var onCancelled =
        purchasing.receive(SATO, new NewReceipt(cancelled.purchaseNumber(), 2, TODAY, 100, key(5)));

    assertThat(messagesOf(again)).containsExactly("入荷済みの発注です。");
    assertThat(messagesOf(onCancelled)).containsExactly("取り消し済みの発注です。");
    assertThat(count("stock_lot")).isEqualTo(1);
    assertThat(count("stock_change")).isEqualTo(1);
  }

  @Test
  @DisplayName("同じ送信ごとの番号の再送は、何も増やさず 1 回目の結果を返す。同じ番号が別の発注にあれば断る")
  void resendReturnsFirstResult() {
    var order = recorded("BA001", 100, ARRIVAL, 1);
    var other = recorded("KA001", 100, ARRIVAL, 2);
    var first = purchasing.receive(SATO, receipt(order, TODAY, 100, 7)).value();

    var again =
        purchasing.receive(SATO, new NewReceipt(order.purchaseNumber(), 1, TODAY, 100, key(7)));
    var elsewhere =
        purchasing.receive(SATO, new NewReceipt(other.purchaseNumber(), 1, TODAY, 100, key(7)));

    assertThat(reasonOf(again)).isEqualTo("duplicate-submission");
    assertThat(((Receipt) again.refusal().details()).lot().lotId()).isEqualTo(first.lot().lotId());
    assertThat(messagesOf(elsewhere)).containsExactly("この送信の番号は、別の発注に使われています。");
    assertThat(count("stock_lot")).isEqualTo(1);
    assertThat(orderStates()).containsExactly("P000001 received", "P000002 pending");
  }

  @Test
  @DisplayName("版が違えば何も変えずに先に変わったことを知らせる")
  void refusesStaleVersion() {
    var order = recorded("BA001", 100, ARRIVAL, 1);
    purchasing.changeArrival(SATO, new ArrivalChange(order.purchaseNumber(), 1, TODAY.plusDays(6)));

    var stale =
        purchasing.receive(SATO, new NewReceipt(order.purchaseNumber(), 1, TODAY, 100, key(2)));

    assertThat(reasonOf(stale)).isEqualTo("changed-by-other");
    assertThat(count("stock_lot")).isZero();
  }

  @ParameterizedTest
  @CsvSource({
    "stock_lot,INSERT",
    "stock_change,INSERT",
    "purchase_order,UPDATE",
    "planned_arrival,DELETE",
    "operation_entry,INSERT"
  })
  @DisplayName("入荷の途中のどの段で失敗しても、在庫も発注の状態も入荷予定も操作の記録も、記録の前のままで、もう一度記録できる")
  void receiveRollsBack(String table, String event) {
    var order = recorded("BA001", 100, ARRIVAL, 1);
    failOn(table, event);

    assertThatThrownBy(() -> purchasing.receive(SATO, receipt(order, TODAY, 100, 2)))
        .isInstanceOf(RuntimeException.class);

    assertThat(orderStates()).containsExactly("P000001 pending");
    assertThat(count("stock_lot")).isZero();
    assertThat(count("stock_change")).isZero();
    assertThat(count("planned_arrival")).isEqualTo(1);
    assertThat(operations()).hasSize(1);
    clearFailures();
    assertThat(purchasing.receive(SATO, receipt(order, TODAY, 100, 2)).isDone()).isTrue();
  }

  @Test
  @DisplayName("同じ発注に 50 本の流れが同時に送っても、入荷分は 1 件だけで、残りは入荷済みか先に変わったことの断り")
  void fiftyConcurrentReceivesRecordOnce() {
    var order = recorded("BA001", 100, ARRIVAL, 1);

    var waited = new java.util.concurrent.ConcurrentLinkedQueue<Long>();
    var results =
        Together.run(
            50,
            person -> {
              var started = System.nanoTime();
              var result =
                  purchasing.receive(
                      person % 2 == 0 ? SATO : TANAKA,
                      new NewReceipt(order.purchaseNumber(), 1, TODAY, 100, key(100 + person)));
              waited.add((System.nanoTime() - started) / 1_000_000);
              return result;
            });

    // 断りは、95% が 3 秒以内、全件が 4 秒以内（要求を送ってから答えを受けるまで）。
    var sorted = waited.stream().sorted().toList();
    assertThat(sorted).hasSize(50);
    assertThat(sorted.get(47)).isLessThanOrEqualTo(3_000);
    assertThat(sorted.getLast()).isLessThanOrEqualTo(4_000);
    var done = results.stream().filter(one -> one instanceof Result<?> r && r.isDone()).count();
    var refusals =
        results.stream()
            .filter(one -> one instanceof Result<?> r && !r.isDone())
            .map(one -> ((Result<?>) one).refusal())
            .toList();
    assertThat(done).isEqualTo(1);
    assertThat(refusals).hasSize(49);
    assertThat(refusals)
        .allSatisfy(refusal ->
            assertThat(List.of("invalid-input", "changed-by-other")).contains(refusal.reason()));
    assertThat(count("stock_lot")).isEqualTo(1);
    assertThat(count("stock_change")).isEqualTo(1);
    assertThat(count("planned_arrival")).isZero();
    assertThat(orderStates()).containsExactly("P000001 received");
    assertThat(operations().stream().filter(one -> one.operationKind().equals("purchase.received")))
        .hasSize(1);
  }

  @Test
  @DisplayName("同じ送信ごとの番号を 20 本の流れが同時に送ると、1 回目だけが記録され、残りは 1 回目の結果を受け取る")
  void concurrentResendsReturnFirst() {
    var order = recorded("BA001", 100, ARRIVAL, 1);

    var results =
        Together.run(
            20,
            person ->
                purchasing.receive(
                    SATO, new NewReceipt(order.purchaseNumber(), 1, TODAY, 100, key(9))));

    assertThat(results.stream().filter(one -> one instanceof Result<?> r && r.isDone())).hasSize(1);
    assertThat(
            results.stream()
                .filter(one -> one instanceof Result<?> r && !r.isDone())
                .map(one -> ((Result<?>) one).refusal().reason()))
        .containsOnly("duplicate-submission");
    assertThat(count("stock_lot")).isEqualTo(1);
  }
}
