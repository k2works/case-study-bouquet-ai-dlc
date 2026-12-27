package bouquet.ordering;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.testing.TestDatabase;
import java.time.LocalDate;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u8")
@DisplayName("受注の個人情報を消す入口（K8。BR45.1 から BR45.3、BR46.3、BR49.5）")
class OrderAnonymizationTest {
  /** 今日は 2026-04-01（日本時間）。 */
  private static final LocalDate TODAY = OrderCase.TODAY;

  private static OrderCase orders;
  private static Ordering ordering;
  private static String customer;

  @BeforeAll
  static void start() {
    orders = new OrderCase(TestDatabase.migrated());
    ordering = orders.app.get(Ordering.class);
  }

  @AfterAll
  static void stop() {
    orders.close();
  }

  @BeforeEach
  void prepare() {
    orders.clear();
    orders.item("BA001", 10);
    orders.product("PR1", "BA001");
    customer = orders.customer().id();
  }

  /** 表へ直接入れる。個人情報の 5 つを持つ受注。 */
  private void order(
      String number, String owner, String status, LocalDate delivery, LocalDate shippedOn) {
    orders
        .owner()
        .sql(
            """
            INSERT INTO shop_order (order_number, customer_id, submission_key, product_code,
                product_name, price, delivery_date, ship_date, recipient_name, recipient_address,
                recipient_phone, sender_name, message, status, ordered_at, shipped_on,
                could_not_ship_on, version)
            VALUES (:number, :owner, :key, 'PR1', '花束', 3300, :delivery, :ship, '届け先 花子',
                '東京都 1-1', '0312345678', '贈り主 太郎', 'おめでとう', :status, now(), :shipped,
                :couldNot, 3)
            """)
        .param("number", number)
        .param("owner", owner)
        .param("key", "key-" + number)
        .param("delivery", java.sql.Date.valueOf(delivery))
        .param("ship", java.sql.Date.valueOf(delivery.minusDays(1)))
        .param("status", status)
        .param("shipped", shippedOn == null ? null : java.sql.Date.valueOf(shippedOn))
        .param(
            "couldNot",
            "could-not-ship".equals(status) ? java.sql.Date.valueOf(delivery.plusDays(1)) : null)
        .update();
  }

  private boolean erased(String number) {
    return orders.count(
            "SELECT count(*) FROM shop_order WHERE order_number = '"
                + number
                + "' AND anonymized_at IS NOT NULL AND recipient_name IS NULL"
                + " AND recipient_address IS NULL AND recipient_phone IS NULL"
                + " AND sender_name IS NULL AND message IS NULL")
        == 1;
  }

  @Test
  @DisplayName("出荷済みは出荷日から 1 年と 1 日で消え、ちょうど 1 年の日はまだ読める。消した番号だけを返す")
  void shippedCountsFromShippedOn() {
    order("O000001", customer, "shipped", TODAY.minusYears(1).plusDays(1), TODAY.minusYears(1));
    order("O000002", customer, "shipped", TODAY.minusYears(1), TODAY.minusYears(1).minusDays(1));

    var first = ordering.anonymizeExpiredOrders(TODAY, 100, null);

    assertThat(first.orderNumbers()).containsExactly("O000002");
    assertThat(first.next()).isNull();
    assertThat(erased("O000002")).isTrue();
    assertThat(erased("O000001")).isFalse();
    // 翌日の処理で、ちょうど 1 年だった受注も消える。前に消した番号は返さない。
    var next = ordering.anonymizeExpiredOrders(TODAY.plusDays(1), 100, null);
    assertThat(next.orderNumbers()).containsExactly("O000001");
  }

  @Test
  @DisplayName("取り消しと出荷できずと出荷前は、届け日から 1 年と 1 日で対象")
  void othersCountFromDeliveryDate() {
    var old = TODAY.minusYears(1).minusDays(1);
    order("O000001", customer, "cancelled", old, null);
    order("O000002", customer, "could-not-ship", old, null);
    order("O000003", customer, "accepted", old, null);
    order("O000004", customer, "bundled", old, null);
    order("O000005", customer, "cancelled", TODAY.minusYears(1), null);

    var result = ordering.anonymizeExpiredOrders(TODAY, 100, null);

    assertThat(result.orderNumbers()).containsExactly("O000001", "O000002", "O000003", "O000004");
    assertThat(erased("O000005")).isFalse();
  }

  @Test
  @DisplayName("受注の版、状態、日付、商品は変わらず、消した日時は最初の値のまま変わらない")
  void keepsBusinessFieldsAndFirstErasedAt() {
    var old = TODAY.minusYears(2);
    order("O000001", customer, "shipped", old.plusDays(1), old);
    ordering.anonymizeExpiredOrders(TODAY, 100, null);
    var firstAt =
        orders
            .owner()
            .sql("SELECT anonymized_at FROM shop_order WHERE order_number = 'O000001'")
            .query(java.sql.Timestamp.class)
            .single();

    var again = ordering.anonymizeExpiredOrders(TODAY, 100, null);

    assertThat(again.orderNumbers()).isEmpty();
    assertThat(
            orders
                .owner()
                .sql("SELECT anonymized_at FROM shop_order WHERE order_number = 'O000001'")
                .query(java.sql.Timestamp.class)
                .single())
        .isEqualTo(firstAt);
    assertThat(
            orders.count(
                "SELECT count(*) FROM shop_order WHERE order_number = 'O000001' AND version = 3"
                    + " AND status = 'shipped' AND product_code = 'PR1' AND price = 3300"))
        .isEqualTo(1);
  }

  @Test
  @DisplayName("区切り: limit まで消して、最後の番号を next に入れる。次の呼び出しは前の続き。ちょうど limit 件なら next が付く")
  void chunks() {
    var old = TODAY.minusYears(2);
    for (var i = 1; i <= 5; i++) {
      order("O00000" + i, customer, "cancelled", old, null);
    }

    var first = ordering.anonymizeExpiredOrders(TODAY, 2, null);
    var second = ordering.anonymizeExpiredOrders(TODAY, 2, first.next());
    var third = ordering.anonymizeExpiredOrders(TODAY, 2, second.next());

    assertThat(first.orderNumbers()).containsExactly("O000001", "O000002");
    assertThat(first.next()).isEqualTo("O000002");
    assertThat(second.orderNumbers()).containsExactly("O000003", "O000004");
    assertThat(second.next()).isEqualTo("O000004");
    assertThat(third.orderNumbers()).containsExactly("O000005");
    assertThat(third.next()).isNull();
    // after に、すでに消した番号を渡しても壊れない。
    assertThat(ordering.anonymizeExpiredOrders(TODAY, 2, "O000001").orderNumbers()).isEmpty();
  }

  @Test
  @DisplayName("得意先で呼ぶと、状態を問わず全受注を消し、前に消した分も含めて全部の番号を返す。何度行っても同じ")
  void byCustomer() {
    var other = orders.customer().id();
    order("O000001", customer, "accepted", TODAY.plusDays(3), null);
    order("O000002", customer, "shipped", TODAY.minusDays(10), TODAY.minusDays(11));
    order("O000003", other, "accepted", TODAY.plusDays(3), null);
    var firstTime = ordering.anonymizeOrdersOfCustomer(customer);
    var secondTime = ordering.anonymizeOrdersOfCustomer(customer);

    assertThat(firstTime).containsExactly("O000001", "O000002");
    assertThat(secondTime).containsExactly("O000001", "O000002");
    assertThat(erased("O000001")).isTrue();
    assertThat(erased("O000002")).isTrue();
    assertThat(erased("O000003")).isFalse();
    assertThat(ordering.anonymizeOrdersOfCustomer("00000000000000000000000000000000")).isEmpty();
  }

  @Test
  @DisplayName("得意先で消すときは、行を注文番号の昇順に押さえる（後ろの行を他が押さえている間、前の行は押さえ済み）")
  void byCustomerLocksRowsInAscendingOrder() throws Exception {
    order("O000001", customer, "shipped", TODAY.minusDays(10), TODAY.minusDays(11));
    order("O000002", customer, "shipped", TODAY.minusDays(10), TODAY.minusDays(11));
    try (var holder = orders.database.ownerDataSource().getConnection()) {
      holder.setAutoCommit(false);
      try (var lock =
          holder.prepareStatement(
              "SELECT 1 FROM shop_order WHERE order_number = 'O000002' FOR UPDATE")) {
        lock.execute();
      }
      var worker = new Thread(() -> ordering.anonymizeOrdersOfCustomer(customer));
      worker.start();
      var firstRowLocked = false;
      try (var probeConnection = orders.database.ownerDataSource().getConnection()) {
        for (var attempt = 0; attempt < 100 && !firstRowLocked; attempt++) {
          Thread.sleep(50);
          try (var probe =
              probeConnection.prepareStatement(
                  "SELECT 1 FROM shop_order WHERE order_number = 'O000001' FOR UPDATE NOWAIT")) {
            probe.execute();
          } catch (java.sql.SQLException e) {
            firstRowLocked = "55P03".equals(e.getSQLState());
          }
        }
      }
      assertThat(firstRowLocked).as("O000002 を待つ間に、O000001 は押さえ済み").isTrue();
      holder.rollback();
      worker.join(10_000);
    }
    assertThat(erased("O000001")).isTrue();
    assertThat(erased("O000002")).isTrue();
  }

  @Test
  @DisplayName("出荷前の受注（受付済みと結束済み）だけを、注文番号の順に返す。全受注の番号は状態を問わない")
  void listsUnshippedAndAll() {
    order("O000003", customer, "bundled", TODAY.plusDays(3), null);
    order("O000001", customer, "accepted", TODAY.plusDays(3), null);
    order("O000002", customer, "shipped", TODAY.minusDays(3), TODAY.minusDays(4));
    order("O000004", customer, "cancelled", TODAY.plusDays(5), null);

    assertThat(ordering.listUnshippedOfCustomer(customer))
        .extracting(UnshippedOrder::orderNumber, UnshippedOrder::status)
        .containsExactly(
            org.assertj.core.groups.Tuple.tuple("O000001", "accepted"),
            org.assertj.core.groups.Tuple.tuple("O000003", "bundled"));
    assertThat(ordering.listOrderNumbersOfCustomer(customer))
        .containsExactly("O000001", "O000002", "O000003", "O000004");
  }

  @Test
  @DisplayName("連番を、今の値、表の最大の番号、atLeast の最も大きいものに進める。何度行っても同じ。atLeast なしは今までどおり")
  void advancesTheSequence() {
    order("O000007", customer, "accepted", TODAY.plusDays(3), null);

    var withoutFloor = ordering.advanceOrderNumberTo();
    var belowMax = ordering.advanceOrderNumberTo(3);
    var higher = ordering.advanceOrderNumberTo(50);
    var again = ordering.advanceOrderNumberTo(50);
    var lower = ordering.advanceOrderNumberTo(10);

    assertThat(withoutFloor).isEqualTo(7);
    assertThat(belowMax).isEqualTo(7);
    assertThat(higher).isEqualTo(50);
    assertThat(again).isEqualTo(50);
    assertThat(lower).isEqualTo(50);
    assertThat(orders.owner().sql("SELECT nextval('order_number_seq')").query(Long.class).single())
        .isEqualTo(51);
  }
}
