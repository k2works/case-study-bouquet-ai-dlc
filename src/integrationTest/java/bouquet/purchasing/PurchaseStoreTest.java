package bouquet.purchasing;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.shared.Page;
import bouquet.shared.database.Transactions;
import bouquet.testing.Together;
import java.time.Instant;
import java.util.HashSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u4")
@DisplayName("発注の保存と読み取り、発注番号の数え場所（BR21.5、BR21.6、BR23.1、BR23.2、BR26.1、NFR7.13）")
class PurchaseStoreTest extends PurchaseCase {
  private static final Instant AT = Instant.parse("2026-04-01T00:15:00Z");

  private static PurchaseStore store() {
    return app.get(PurchaseStore.class);
  }

  private static PurchaseOrder order(String number, String itemCode, String key) {
    return new PurchaseOrder(
        number,
        itemCode,
        "S1",
        "花の市場",
        "03-1111-1111",
        100,
        50,
        100,
        TODAY,
        TODAY.plusDays(3),
        "pending",
        null,
        null,
        null,
        key,
        null,
        1,
        "sato",
        "sato",
        AT);
  }

  @Test
  @DisplayName("発注を足して読むと、控えと送信ごとの番号、版が、そのまま戻る")
  void insertsAndFinds() {
    store().insert(order("P000001", "BA001", "key-1"));

    var found = store().find("P000001").orElseThrow();

    assertThat(found.supplierName()).isEqualTo("花の市場");
    assertThat(found.supplierContact()).isEqualTo("03-1111-1111");
    assertThat(found.purchaseUnit()).isEqualTo(100);
    assertThat(found.submissionKey()).isEqualTo("key-1");
    assertThat(found.version()).isEqualTo(1);
    assertThat(found.expectedArrivalDate()).isEqualTo(TODAY.plusDays(3));
    assertThat(store().findBySubmissionKey("key-1")).isPresent();
    assertThat(store().findBySubmissionKey("none")).isEmpty();
    assertThat(store().find("P000099")).isEmpty();
  }

  @Test
  @DisplayName("版つきの更新は、状態が入荷待ちで版が同じときだけ 1 行を変え、版を 1 つ進める")
  void updatesOnlyWhenVersionMatches() {
    store().insert(order("P000001", "BA001", null));

    assertThat(store().changeArrival("P000001", 2, TODAY.plusDays(9), "sato", AT)).isZero();
    assertThat(store().changeArrival("P000001", 1, TODAY.plusDays(9), "tanaka", AT)).isEqualTo(1);

    var changed = store().find("P000001").orElseThrow();
    assertThat(changed.expectedArrivalDate()).isEqualTo(TODAY.plusDays(9));
    assertThat(changed.version()).isEqualTo(2);
    assertThat(changed.updatedBy()).isEqualTo("tanaka");

    assertThat(store().cancel("P000001", 1, "sato", AT)).isZero();
    assertThat(store().cancel("P000001", 2, "sato", AT)).isEqualTo(1);
    assertThat(store().cancel("P000001", 3, "sato", AT)).isZero();
    assertThat(store().find("P000001").orElseThrow().status()).isEqualTo("cancelled");
  }

  @Test
  @DisplayName("一覧は、発注番号の新しい順に 50 件ずつ、直前の最後の番号より小さいものを読み、状態で絞り込める")
  void listsNewestFirstByFifty() {
    for (var i = 1; i <= 120; i++) {
      insertOrder(
          "P%06d".formatted(i), "BA001", i % 2 == 0 ? "pending" : "cancelled", TODAY.plusDays(3));
    }

    var first = store().list(StatusFilter.ALL, TODAY, null, Page.SIZE + 1);
    var second =
        store().list(StatusFilter.ALL, TODAY, first.get(49).purchaseNumber(), Page.SIZE + 1);
    var third =
        store().list(StatusFilter.ALL, TODAY, second.get(49).purchaseNumber(), Page.SIZE + 1);

    assertThat(first).hasSize(51);
    assertThat(first.getFirst().purchaseNumber()).isEqualTo("P000120");
    assertThat(second.getFirst().purchaseNumber()).isEqualTo("P000070");
    assertThat(third).hasSize(20);
    assertThat(third.getLast().purchaseNumber()).isEqualTo("P000001");
    assertThat(store().list(StatusFilter.CANCELLED, TODAY, null, 200)).hasSize(60);
    assertThat(store().list(StatusFilter.PENDING, TODAY, null, 200)).hasSize(60);
  }

  @Test
  @DisplayName("入荷待ちと未入荷は、保存した状態が同じ入荷待ちを、入荷予定日が今日より前かで分ける。当日は入荷待ち")
  void splitsPendingAndOverdue() {
    insertOrder("P000001", "BA001", "pending", TODAY.minusDays(1));
    insertOrder("P000002", "BA001", "pending", TODAY);
    insertOrder("P000003", "BA001", "pending", TODAY.plusDays(1));

    assertThat(store().list(StatusFilter.OVERDUE, TODAY, null, 50))
        .extracting(PurchaseOrder::purchaseNumber)
        .containsExactly("P000001");
    assertThat(store().list(StatusFilter.PENDING, TODAY, null, 50))
        .extracting(PurchaseOrder::purchaseNumber)
        .containsExactly("P000003", "P000002");
    assertThat(store().countOverdue(TODAY)).isEqualTo(1);
    assertThat(store().countOverdue(TODAY.plusDays(1))).isEqualTo(2);
    assertThat(store().countArrivingOn(TODAY)).isEqualTo(1);
    assertThat(store().countArrivingOn(TODAY.plusDays(1))).isEqualTo(1);
  }

  @Test
  @DisplayName("未入荷の読み取りは、入荷予定日の古い順、同じ日は発注番号の順に、上限の件数まで返す")
  void readsOverdueInOrder() {
    insertOrder("P000004", "BA001", "pending", TODAY.minusDays(1));
    insertOrder("P000002", "BA001", "pending", TODAY.minusDays(1));
    insertOrder("P000003", "BA001", "pending", TODAY.minusDays(5));
    insertOrder("P000001", "BA001", "pending", TODAY.plusDays(5));

    assertThat(store().readOverdue(TODAY, 3))
        .extracting(PurchaseOrder::purchaseNumber)
        .containsExactly("P000003", "P000002", "P000004");
    assertThat(store().readOverdue(TODAY, 2)).hasSize(2);
  }

  @Test
  @DisplayName("同じ単品の入荷待ちと未入荷だけを、発注番号の順に読む。取り消しと別の単品は含めない")
  void readsOpenOrdersOfItem() {
    insertOrder("P000002", "BA001", "pending", TODAY.minusDays(1));
    insertOrder("P000001", "BA001", "pending", TODAY.plusDays(2));
    insertOrder("P000003", "BA001", "cancelled", TODAY.plusDays(2));
    insertOrder("P000004", "KA001", "pending", TODAY.plusDays(2));

    assertThat(store().openOrdersOf("BA001"))
        .extracting(PurchaseOrder::purchaseNumber)
        .containsExactly("P000001", "P000002");
  }

  @Test
  @DisplayName("数え場所は 1 ずつ進み、発注の表にある最大の番号より後ろへ進めてから使う")
  void takesNumbersInOrder() {
    assertThat(takeNumber()).isEqualTo(1);
    assertThat(takeNumber()).isEqualTo(2);

    insertOrder("P000050", "BA001", "pending", TODAY.plusDays(2));
    database.asOwner().sql("UPDATE purchase_number_counter SET last_number = 0").update();

    assertThat(takeNumber()).isEqualTo(51);
    assertThat(counter()).isEqualTo(51);
  }

  @Test
  @DisplayName("取り消した発注の番号は、再び使わない")
  void doesNotReuseCancelledNumbers() {
    assertThat(takeNumber()).isEqualTo(1);
    insertOrder("P000001", "BA001", "cancelled", TODAY);

    assertThat(takeNumber()).isEqualTo(2);
  }

  @Test
  @DisplayName("10 人が 20 回ずつ同時に取っても、番号は重ならず、穴もない")
  void takesUniqueNumbersConcurrently() {
    var results =
        Together.run(
            10,
            person -> {
              var numbers = new java.util.ArrayList<Integer>();
              for (var i = 0; i < 20; i++) {
                numbers.add(takeNumber());
              }
              return numbers;
            });

    var all = new HashSet<Integer>();
    results.forEach(result -> all.addAll(castList(result)));
    assertThat(all).hasSize(200);
    assertThat(all).contains(1, 200);
    assertThat(counter()).isEqualTo(200);
  }

  @SuppressWarnings("unchecked")
  private static java.util.List<Integer> castList(Object result) {
    return (java.util.List<Integer>) result;
  }

  private static int takeNumber() {
    return app.get(Transactions.class)
        .runInOneTransaction(SATO, () -> bouquet.shared.Result.done(store().nextNumber()))
        .value();
  }
}
