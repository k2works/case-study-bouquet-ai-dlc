package bouquet.purchasing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bouquet.shared.Result;
import bouquet.testing.Together;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@Tag("u4")
@DisplayName("発注の取り消しと入荷予定日の変更（US4.3、US4.5、BR23.4、BR23.5、BR25、BR27.2）")
class PurchaseChangeTest extends PurchaseCase {
  private static final LocalDate ARRIVAL = TODAY.plusDays(3);

  // ---- 取り消し ----

  @Test
  @DisplayName("入荷待ちを取り消すと、状態が取り消しになり、入荷予定が外れ、操作の記録が残る")
  void cancelsPending() {
    var order = recorded("BA001", 100, ARRIVAL, 1);

    var cancelled = purchasing.cancel(TANAKA, order.purchaseNumber(), order.version()).value();

    assertThat(cancelled.status()).isEqualTo("cancelled");
    assertThat(cancelled.version()).isEqualTo(2);
    assertThat(cancelled.updatedBy()).isEqualTo("tanaka");
    assertThat(count("planned_arrival")).isZero();
    assertThat(operations())
        .extracting("operationKind")
        .containsExactly("purchase.recorded", "purchase.cancelled");
  }

  @Test
  @DisplayName("未入荷（入荷予定日が過ぎた入荷待ち）も取り消せる")
  void cancelsOverdue() {
    var order = recorded("BA001", 100, ARRIVAL, 1);
    clock.set("2026-04-10T00:15:00Z");

    assertThat(purchasing.cancel(SATO, order.purchaseNumber(), order.version()).isDone()).isTrue();
  }

  @Test
  @DisplayName("入荷済みと取り消し済みは取り消せず、何も変わらない")
  void refusesCancelOfFinishedOrders() {
    var received = recorded("BA001", 100, ARRIVAL, 1);
    purchasing.receive(SATO, new NewReceipt(received.purchaseNumber(), 1, TODAY, 100, key(11)));
    var cancelled = recorded("KA001", 100, ARRIVAL, 2);
    purchasing.cancel(SATO, cancelled.purchaseNumber(), 1);

    var first = purchasing.cancel(SATO, received.purchaseNumber(), 2);
    var second = purchasing.cancel(SATO, cancelled.purchaseNumber(), 2);

    assertThat(reasonOf(first)).isEqualTo("invalid-input");
    assertThat(messagesOf(first)).containsExactly("入荷済みの発注は取り消せません。");
    assertThat(messagesOf(second)).containsExactly("取り消し済みの発注は取り消せません。");
    assertThat(orderStates()).containsExactly("P000001 received", "P000002 cancelled");
  }

  @Test
  @DisplayName("版が違えば、何も変えずに先に変わったことを知らせる。ない発注は not-found")
  void refusesStaleVersion() {
    var order = recorded("BA001", 100, ARRIVAL, 1);
    purchasing.changeArrival(SATO, new ArrivalChange(order.purchaseNumber(), 1, TODAY.plusDays(5)));

    var stale = purchasing.cancel(SATO, order.purchaseNumber(), 1);

    assertThat(reasonOf(stale)).isEqualTo("changed-by-other");
    assertThat(orderStates()).containsExactly("P000001 pending");
    assertThat(count("planned_arrival")).isEqualTo(1);
    assertThat(reasonOf(purchasing.cancel(SATO, "P000099", 1))).isEqualTo("not-found");
  }

  @ParameterizedTest
  @CsvSource({"purchase_order,UPDATE", "planned_arrival,DELETE", "operation_entry,INSERT"})
  @DisplayName("取り消しの途中のどの段で失敗しても、状態も入荷予定も操作の記録も、前のまま")
  void cancelRollsBack(String table, String event) {
    var order = recorded("BA001", 100, ARRIVAL, 1);
    failOn(table, event);

    assertThatThrownBy(() -> purchasing.cancel(SATO, order.purchaseNumber(), 1))
        .isInstanceOf(RuntimeException.class);

    assertThat(orderStates()).containsExactly("P000001 pending");
    assertThat(count("planned_arrival")).isEqualTo(1);
    assertThat(operations()).hasSize(1);
    clearFailures();
    assertThat(purchasing.cancel(SATO, order.purchaseNumber(), 1).isDone()).isTrue();
  }

  @Test
  @DisplayName("2 人が同時に取り消すと、片方だけが効く")
  void concurrentCancelsOnlyOne() {
    var order = recorded("BA001", 100, ARRIVAL, 1);

    var results = Together.run(2, person -> purchasing.cancel(SATO, order.purchaseNumber(), 1));

    assertThat(results.stream().filter(one -> one instanceof Result<?> r && r.isDone())).hasSize(1);
    assertThat(operations())
        .extracting("operationKind")
        .containsExactly("purchase.recorded", "purchase.cancelled");
  }

  // ---- 入荷予定日の変更 ----

  @Test
  @DisplayName("入荷予定日を変えると、入荷予定が同じ番号で置き換わり、版が進み、操作の記録が残る。数は二重にならない")
  void changesArrival() {
    var order = recorded("BA001", 100, ARRIVAL, 1);

    var changed =
        purchasing
            .changeArrival(TANAKA, new ArrivalChange(order.purchaseNumber(), 1, TODAY.plusDays(8)))
            .value();

    assertThat(changed.expectedArrivalDate()).isEqualTo(TODAY.plusDays(8));
    assertThat(changed.version()).isEqualTo(2);
    assertThat(
            database
                .asOwner()
                .sql(
                    "SELECT purchase_number || ' ' || expected_arrival_date || ' ' || quantity FROM planned_arrival")
                .query(String.class)
                .list())
        .containsExactly("P000001 2026-04-09 100");
    assertThat(operations().getLast().operationKind()).isEqualTo("purchase.arrival-changed");
    assertThat(operations().getLast().content()).contains("2026-04-04", "2026-04-09");
  }

  @Test
  @DisplayName("未入荷を今日以降の日に変えると、入荷待ちに戻る")
  void overdueReturnsToPending() {
    var order = recorded("BA001", 100, ARRIVAL, 1);
    clock.set("2026-04-10T00:15:00Z");
    assertThat(
            purchasing
                .find(order.purchaseNumber())
                .orElseThrow()
                .stateOn(LocalDate.of(2026, 4, 10))
                .label())
        .isEqualTo("未入荷");

    var changed =
        purchasing
            .changeArrival(
                SATO, new ArrivalChange(order.purchaseNumber(), 1, LocalDate.of(2026, 4, 10)))
            .value();

    assertThat(changed.stateOn(LocalDate.of(2026, 4, 10)).label()).isEqualTo("入荷待ち");
  }

  @ParameterizedTest
  @CsvSource({
    "2026-04-02,入荷予定日は 4 月 3 日以降にしてください。",
    "2026-07-01,入荷予定日は 6 月 30 日までにしてください。在庫予定は 90 日先まで見ます。年や月の打ち間違いがないか確かめてください。"
  })
  @DisplayName("入荷待ちは今日 + リードタイム以降、今日 + 90 日までだけに変えられる。範囲外は何も変えない")
  void refusesOutOfRangeChange(LocalDate date, String message) {
    var order = recorded("BA001", 100, ARRIVAL, 1);

    var refused =
        purchasing.changeArrival(SATO, new ArrivalChange(order.purchaseNumber(), 1, date));

    assertThat(reasonOf(refused)).isEqualTo("invalid-input");
    assertThat(messagesOf(refused)).containsExactly(message);
    assertThat(purchasing.find(order.purchaseNumber()).orElseThrow().version()).isEqualTo(1);
  }

  @Test
  @DisplayName("未入荷の変更は今日以降なら受け付け、昨日は断る。入荷済みと取り消し済みと版違いは断る")
  void refusesChangeOfOtherStates() {
    var overdue = recorded("BA001", 100, ARRIVAL, 1);
    var cancelled = recorded("KA001", 100, ARRIVAL, 2);
    purchasing.cancel(SATO, cancelled.purchaseNumber(), 1);
    clock.set("2026-04-10T00:15:00Z");

    assertThat(
            purchasing
                .changeArrival(
                    SATO, new ArrivalChange(overdue.purchaseNumber(), 1, LocalDate.of(2026, 4, 9)))
                .isDone())
        .isFalse();
    assertThat(
            reasonOf(
                purchasing.changeArrival(
                    SATO,
                    new ArrivalChange(cancelled.purchaseNumber(), 2, LocalDate.of(2026, 4, 12)))))
        .isEqualTo("invalid-input");
    assertThat(
            reasonOf(
                purchasing.changeArrival(
                    SATO,
                    new ArrivalChange(overdue.purchaseNumber(), 9, LocalDate.of(2026, 4, 12)))))
        .isEqualTo("changed-by-other");
    assertThat(
            purchasing
                .changeArrival(
                    SATO, new ArrivalChange(overdue.purchaseNumber(), 1, LocalDate.of(2026, 4, 10)))
                .isDone())
        .isTrue();
  }

  @ParameterizedTest
  @CsvSource({"purchase_order,UPDATE", "planned_arrival,INSERT", "operation_entry,INSERT"})
  @DisplayName("日付の変更の途中のどの段で失敗しても、発注も入荷予定も操作の記録も、前のまま")
  void changeRollsBack(String table, String event) {
    var order = recorded("BA001", 100, ARRIVAL, 1);
    failOn(table, event);

    assertThatThrownBy(() ->
            purchasing.changeArrival(
                SATO, new ArrivalChange(order.purchaseNumber(), 1, TODAY.plusDays(8))))
        .isInstanceOf(RuntimeException.class);

    var read = purchasing.find(order.purchaseNumber()).orElseThrow();
    assertThat(read.expectedArrivalDate()).isEqualTo(ARRIVAL);
    assertThat(read.version()).isEqualTo(1);
    assertThat(
            database
                .asOwner()
                .sql("SELECT expected_arrival_date FROM planned_arrival")
                .query(LocalDate.class)
                .single())
        .isEqualTo(ARRIVAL);
    assertThat(operations()).hasSize(1);
  }
}
