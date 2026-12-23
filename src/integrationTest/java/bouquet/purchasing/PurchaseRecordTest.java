package bouquet.purchasing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bouquet.catalog.Catalog;
import bouquet.testing.Fixtures;
import bouquet.testing.Together;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@Tag("u4")
@DisplayName("発注の記録（US4.1、US4.2、BR21、BR22、BR27.3、BR27.4、NFR7.9、NFR7.11）")
class PurchaseRecordTest extends PurchaseCase {
  private static final LocalDate ARRIVAL = TODAY.plusDays(3);

  @Test
  @DisplayName("記録すると、控えを残した入荷待ちの発注ができ、入荷予定が加わり、使われた印が付き、操作の記録が 1 件残る")
  void recordsOrder() {
    var order = purchasing.record(SATO, purchase("BA001", 120, ARRIVAL, 1)).value();

    assertThat(order.purchaseNumber()).isEqualTo("P000001");
    assertThat(order.status()).isEqualTo("pending");
    assertThat(order.requiredQuantity()).isEqualTo(120);
    assertThat(order.orderedQuantity()).isEqualTo(200);
    assertThat(order.orderedDate()).isEqualTo(TODAY);
    assertThat(order.supplierName()).isEqualTo("花の市場");
    assertThat(order.supplierContact()).isEqualTo("03-1111-1111");
    assertThat(order.purchaseUnit()).isEqualTo(100);
    assertThat(order.createdBy()).isEqualTo("sato");
    assertThat(order.version()).isEqualTo(1);
    assertThat(orderStates()).containsExactly("P000001 pending");
    assertThat(
            database
                .asOwner()
                .sql(
                    "SELECT purchase_number || ' ' || item_code || ' ' || expected_arrival_date || ' ' || quantity FROM planned_arrival")
                .query(String.class)
                .list())
        .containsExactly("P000001 BA001 2026-04-04 200");
    var catalog = app.get(Catalog.class);
    assertThat(catalog.findItem("BA001").orElseThrow().isUsed()).isTrue();
    assertThat(catalog.findSupplier("S1").orElseThrow().isUsed()).isTrue();
    assertThat(operations()).hasSize(1);
    var logged = operations().getFirst();
    assertThat(logged.operationKind()).isEqualTo("purchase.recorded");
    assertThat(logged.staffId()).isEqualTo("sato");
    assertThat(logged.targetId()).isEqualTo("P000001");
    assertThat(logged.content()).contains("BA001", "200").doesNotContain("03-1111-1111");
  }

  @Test
  @DisplayName("本数を変えて、より多い倍数にでき、控えは後から基本情報が変わっても変わらない。仕入先へは送らない")
  void keepsCopyAfterBasicInfoChanges() {
    var order =
        purchasing.record(SATO, new NewPurchase("BA001", 120, 300, ARRIVAL, key(1))).value();
    database
        .asOwner()
        .sql("UPDATE supplier SET name = '別の名前', contact = '090' WHERE supplier_id = 'S1'")
        .update();
    database.asOwner().sql("UPDATE item SET purchase_unit = 50 WHERE item_code = 'BA001'").update();

    var read = purchasing.find(order.purchaseNumber()).orElseThrow();

    assertThat(read.orderedQuantity()).isEqualTo(300);
    assertThat(read.supplierName()).isEqualTo("花の市場");
    assertThat(read.purchaseUnit()).isEqualTo(100);
  }

  @Test
  @DisplayName("取り消した番号を再び使わず、番号は発注ごとに 1 つずつ進む")
  void numbersIncreaseAndAreNotReused() {
    recorded("BA001", 100, ARRIVAL, 1);
    var second = recorded("KA001", 100, ARRIVAL, 2);
    purchasing.cancel(SATO, second.purchaseNumber(), second.version());

    assertThat(recorded("BA001", 100, ARRIVAL, 3).purchaseNumber()).isEqualTo("P000003");
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      textBlock =
          """
          0   | 100 | 2026-04-04 | requiredQuantity | 必要な本数は 1 以上の整数を入れてください。
          120 | 150 | 2026-04-04 | orderedQuantity  | 発注する本数は 100 の倍数にしてください。
          120 | 100 | 2026-04-04 | orderedQuantity  | 必要な本数に足りません。最小は 200 本です。
          100001 | 100000 | 2026-04-04 | requiredQuantity | 必要な本数は 100000 本までです（購入単位数 100）。
          100 | 100 | 2026-04-02 | expectedArrivalDate | 入荷予定日は 4 月 3 日以降にしてください。
          100 | 100 | 2026-07-01 | expectedArrivalDate | 入荷予定日は 6 月 30 日までにしてください。在庫予定は 90 日先まで見ます。年や月の打ち間違いがないか確かめてください。
          """)
  @DisplayName("本数と入荷予定日の範囲外は断り、何も変わらない")
  void refusesInvalidInput(
      int required, int ordered, LocalDate expected, String field, String message) {
    var result =
        purchasing.record(SATO, new NewPurchase("BA001", required, ordered, expected, key(1)));

    assertThat(reasonOf(result)).isEqualTo("invalid-input");
    assertThat(fieldsOf(result)).contains(field);
    assertThat(result.refusal().fieldErrors()).extracting("message").contains(message);
    assertThat(orderStates()).isEmpty();
    assertThat(count("planned_arrival")).isZero();
    assertThat(counter()).isZero();
    assertThat(operations()).isEmpty();
  }

  @Test
  @DisplayName("単品がない、入荷予定日がない、必要な本数がない送信は、項目ごとの断りになる")
  void refusesMissingFields() {
    var result = purchasing.record(SATO, new NewPurchase("NONE", null, null, null, key(1)));

    assertThat(reasonOf(result)).isEqualTo("invalid-input");
    assertThat(fieldsOf(result)).contains("itemCode");
    var noDate = purchasing.record(SATO, new NewPurchase("BA001", 100, null, null, key(1)));
    assertThat(fieldsOf(noDate)).contains("expectedArrivalDate");
    assertThat(count("purchase_order")).isZero();
  }

  @Test
  @DisplayName("送信ごとの番号は、空でなく長さが 100 まで。確認用の投入だけ番号なしを許す")
  void checksSubmissionKey() {
    var tooLong =
        purchasing.record(SATO, new NewPurchase("BA001", 100, null, ARRIVAL, "x".repeat(101)));
    var empty = purchasing.record(SATO, new NewPurchase("BA001", 100, null, ARRIVAL, ""));

    assertThat(reasonOf(tooLong)).isEqualTo("invalid-input");
    assertThat(reasonOf(empty)).isEqualTo("invalid-input");
    assertThat(purchasing.record(SATO, new NewPurchase("BA001", 100, null, ARRIVAL, null)).isDone())
        .isTrue();
    assertThat(orderStates()).containsExactly("P000001 pending");
  }

  @Test
  @DisplayName("リードタイムが 90 日を超える単品は、最短の日まで受け付ける")
  void acceptsEarliestBeyondLimit() {
    database
        .asOwner()
        .sql("UPDATE item SET lead_time_days = 120 WHERE item_code = 'BA001'")
        .update();

    assertThat(purchasing.record(SATO, purchase("BA001", 100, TODAY.plusDays(120), 1)).isDone())
        .isTrue();
    assertThat(purchasing.record(SATO, purchase("BA001", 100, TODAY.plusDays(121), 2)).isDone())
        .isFalse();
  }

  @Test
  @DisplayName("停止中の単品は、不足がなければ記録できず、不足があるときだけ記録できる")
  void stoppedItemNeedsShortage() {
    Fixtures.stop(database.asOwner(), "item", "BA001");

    var refused = purchasing.record(SATO, purchase("BA001", 100, ARRIVAL, 1));

    assertThat(reasonOf(refused)).isEqualTo("invalid-input");
    assertThat(messagesOf(refused)).containsExactly("この単品は停止中で、不足もないため、発注できません。");
    assertThat(orderStates()).isEmpty();

    Fixtures.product(database.asOwner(), "HT001", "BA001");
    database
        .asOwner()
        .sql(
            "INSERT INTO planned_use (planned_use_id, order_number, item_code, ship_date, quantity)"
                + " VALUES ('U1', 'O1', 'BA001', '2026-04-10', 50)")
        .update();
    assertThat(purchasing.record(SATO, purchase("BA001", 100, ARRIVAL, 2)).isDone()).isTrue();
  }

  @Test
  @DisplayName("同じ単品の入荷待ちがあっても、止めずに記録でき、一覧に出る")
  void allowsSecondOrderOfSameItem() {
    recorded("BA001", 100, ARRIVAL, 1);
    recorded("BA001", 100, ARRIVAL, 2);

    assertThat(purchasing.openOrdersOf("BA001")).hasSize(2);
  }

  // ---- 途中で失敗したときの全部戻り（NFR7.9）----

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      textBlock =
          """
          item                    | UPDATE
          purchase_number_counter | UPDATE
          purchase_order          | INSERT
          planned_arrival         | INSERT
          operation_entry         | INSERT
          """)
  @DisplayName("途中のどの段で失敗しても、発注も入荷予定も数え場所も使われた印も操作の記録も、記録の前のまま")
  void rollsBackEverythingOnFailure(String table, String event) {
    failOn(table, event);

    assertThatThrownBy(() -> purchasing.record(SATO, purchase("BA001", 100, ARRIVAL, 1)))
        .isInstanceOf(RuntimeException.class);

    assertThat(count("purchase_order")).isZero();
    assertThat(count("planned_arrival")).isZero();
    assertThat(counter()).isZero();
    assertThat(count("operation_entry")).isZero();
    var catalog = app.get(Catalog.class);
    assertThat(catalog.findItem("BA001").orElseThrow().isUsed()).isFalse();
    assertThat(catalog.findSupplier("S1").orElseThrow().isUsed()).isFalse();

    clearFailures();
    assertThat(purchasing.record(SATO, purchase("BA001", 100, ARRIVAL, 1)).isDone()).isTrue();
  }

  // ---- 送信ごとの番号（BR21.10）----

  @Test
  @DisplayName("同じ番号の 2 回目は、何も増やさず 1 回目の内容を返す")
  void secondSubmissionReturnsFirst() {
    var first = purchasing.record(SATO, purchase("BA001", 100, ARRIVAL, 1)).value();

    var second = purchasing.record(SATO, purchase("BA001", 100, ARRIVAL, 1));

    assertThat(reasonOf(second)).isEqualTo("duplicate-submission");
    assertThat(second.refusal().details()).isEqualTo(first);
    assertThat(orderStates()).containsExactly("P000001 pending");
    assertThat(counter()).isEqualTo(1);
    assertThat(operations()).hasSize(1);
    assertThat(count("planned_arrival")).isEqualTo(1);
  }

  @Test
  @DisplayName("同じ番号で中身が違えば断り、別の番号なら同じ中身でも別の発注にする")
  void sameKeyDifferentContent() {
    purchasing.record(SATO, purchase("BA001", 100, ARRIVAL, 1));

    var differs = purchasing.record(SATO, purchase("BA001", 200, ARRIVAL, 1));
    var other = purchasing.record(SATO, purchase("BA001", 100, ARRIVAL, 2));

    assertThat(reasonOf(differs)).isEqualTo("invalid-input");
    assertThat(other.isDone()).isTrue();
    assertThat(orderStates()).hasSize(2);
  }

  @Test
  @DisplayName("同じ番号を 10 本の流れが同時に送っても、発注は 1 件だけで、残りは 1 回目の内容を受け取る")
  void concurrentSameKeyRecordsOnce() {
    var results =
        Together.run(10, person -> purchasing.record(SATO, purchase("BA001", 100, ARRIVAL, 7)));

    var done =
        results.stream()
            .filter(one -> one instanceof bouquet.shared.Result<?> r && r.isDone())
            .count();
    var duplicates =
        results.stream()
            .filter(one ->
                one instanceof bouquet.shared.Result<?> r
                    && !r.isDone()
                    && r.refusal().reason().equals("duplicate-submission"))
            .count();
    assertThat(done).isEqualTo(1);
    assertThat(duplicates).isEqualTo(9);
    assertThat(orderStates()).hasSize(1);
    assertThat(count("planned_arrival")).isEqualTo(1);
    assertThat(operations()).hasSize(1);
  }

  // ---- 不足から始める（BR22.2、BR22.3、BR21.8）----

  @Test
  @DisplayName("不足から始めると、単品と不足の本数と不足の日が入る。間に合うなら、その日を入荷予定日にする")
  void draftFromShortage() {
    var draft = purchasing.draft("BA001", 120, TODAY.plusDays(10)).value();

    assertThat(draft.item().itemCode()).isEqualTo("BA001");
    assertThat(draft.requiredQuantity()).isEqualTo(120);
    assertThat(draft.expectedArrivalDate()).isEqualTo(TODAY.plusDays(10));
    assertThat(draft.isTooLate()).isFalse();
  }

  @Test
  @DisplayName("間に合わない不足からは、最短の日を入れて、間に合わないことを示す")
  void draftTooLate() {
    var draft = purchasing.draft("BA001", 120, TODAY.plusDays(1)).value();

    assertThat(draft.expectedArrivalDate()).isEqualTo(TODAY.plusDays(2));
    assertThat(draft.isTooLate()).isTrue();
    assertThat(draft.neededDate()).isEqualTo(TODAY.plusDays(1));
  }

  @Test
  @DisplayName("不足の本数が上限を超えるときは、入れられる最大の本数にして示す。ない単品は断る。同じ単品の入荷待ちを添える")
  void draftCapsAndListsOpenOrders() {
    recorded("BA001", 100, ARRIVAL, 1);

    var draft = purchasing.draft("BA001", 150_000, TODAY.plusDays(10)).value();

    assertThat(draft.requiredQuantity()).isEqualTo(100_000);
    assertThat(draft.isCapped()).isTrue();
    assertThat(draft.openOrders()).hasSize(1);
    assertThat(purchasing.draft("NONE", 10, TODAY).isDone()).isFalse();
  }
}
