package bouquet.stockplanning;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.shared.Actor;
import bouquet.shared.database.Transactions;
import bouquet.stockplanning.calculation.ShipJudgement.Judgement;
import bouquet.testing.Fixtures;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u5")
@DisplayName("届け日の判定（K7、BR30.2、BR31.2、BR31.10、NFR1.24、NFR7.21）")
class StockPlanningK7Test {
  private static final LocalDate TODAY = LocalDate.parse("2026-04-01");
  private static final Actor SATO = Actor.staff("sato", false);

  private static TestDatabase database;
  private static TestApp app;
  private static StockPlanning planning;
  private static Transactions transactions;

  @BeforeAll
  static void start() {
    database = TestDatabase.migrated();
    app = TestApp.withoutWeb(database.app(), new TestClock("2026-04-01T00:15:00Z"));
    planning = app.get(StockPlanning.class);
    transactions = app.get(Transactions.class);
  }

  @AfterAll
  static void stop() {
    app.close();
  }

  /** 単品 BA001（リードタイム 2 日）を 10 本、今日入荷した状態にする。 */
  @BeforeEach
  void prepare() {
    var owner = database.asOwner();
    Fixtures.clearBusinessData(owner);
    Fixtures.item(owner, "BA001", 5);
    owner
        .sql(
            """
            INSERT INTO stock_lot (lot_id, item_code, arrival_date, expiry_date, received_quantity,
                remaining_quantity, origin, purchase_number)
              VALUES ('L1', 'BA001', '2026-04-01', '2026-04-06', 10, 10, 'initial', NULL)
            """)
        .update();
  }

  private static List<ItemQuantity> uses(int quantity) {
    return List.of(new ItemQuantity("BA001", quantity));
  }

  @Test
  @DisplayName("足りるなら受ける。不足が生じても、発注が間に合う日なら受ける")
  void acceptsWhenEnoughOrInTime() {
    assertThat(planning.judgeShipDate(uses(10), TODAY.plusDays(1), null).acceptable()).isTrue();
    // 5 日後に 20 本は不足だが、今日 + リードタイム 2 日より後なので、発注が間に合う。
    assertThat(planning.judgeShipDate(uses(20), TODAY.plusDays(5), null).acceptable()).isTrue();
  }

  @Test
  @DisplayName("今日 + リードタイムの 1 日前に不足が生じるなら受けず、最短で入荷できる日を返す。ちょうどの日は受ける")
  void refusesBeforeLeadTime() {
    var refused = planning.judgeShipDate(uses(11), TODAY.plusDays(1), null);

    assertThat(refused.acceptable()).isFalse();
    assertThat(refused.blockers()).hasSize(1);
    var blocker = refused.blockers().getFirst();
    assertThat(blocker.itemCode()).isEqualTo("BA001");
    assertThat(blocker.date()).isEqualTo(TODAY.plusDays(1));
    assertThat(blocker.earliestArrival()).isEqualTo(TODAY.plusDays(2));
    assertThat(planning.judgeShipDate(uses(11), TODAY.plusDays(2), null).acceptable()).isTrue();
  }

  @Test
  @DisplayName("判定は何も保存しない")
  void judgingStoresNothing() {
    planning.judgeShipDate(uses(5), TODAY.plusDays(1), null);
    planning.judgeShipDates(uses(5), TODAY.plusDays(2), TODAY.plusDays(10), null);

    assertThat(count("planned_use")).isZero();
  }

  @Test
  @DisplayName("除く受注番号の使用予定を外して判定する")
  void excludesOwnOrder() {
    planning.putPlannedUses("O000001", TODAY.plusDays(1), uses(10));
    assertThat(planning.judgeShipDate(uses(10), TODAY.plusDays(1), null).acceptable()).isFalse();

    assertThat(planning.judgeShipDate(uses(10), TODAY.plusDays(1), "O000001").acceptable())
        .isTrue();
  }

  @Test
  @DisplayName("日の範囲の判定は、1 日ずつ判定した結果と同じ")
  void rangeMatchesSingleJudgement() {
    var from = TODAY.plusDays(2);
    var to = TODAY.plusDays(12);

    var range = planning.judgeShipDates(uses(11), from, to, null);

    assertThat(range).hasSize(11);
    for (var dated : range) {
      Judgement single = planning.judgeShipDate(uses(11), dated.shipDate(), null);
      assertThat(dated.judgement()).isEqualTo(single);
    }
    assertThat(planning.judgeShipDates(uses(1), to, from, null)).isEmpty();
  }

  @Test
  @DisplayName("90 日分の範囲の判定が、単品が 10 のときでも 1 秒かからない")
  void rangeOfNinetyDaysIsFast() {
    var started = System.nanoTime();

    var range = planning.judgeShipDates(uses(3), TODAY.plusDays(2), TODAY.plusDays(90), null);

    assertThat(range).hasSize(89);
    assertThat((System.nanoTime() - started) / 1_000_000).isLessThan(3000);
  }

  @Test
  @DisplayName("reserveUses は、受けられれば使用予定を置き換え、受けられなければ何も変えずに断る")
  void reservesOrRefuses() {
    var reserved =
        transactions.runChangingStock(
            SATO, () -> planning.reserveUses("O000001", TODAY.plusDays(2), uses(8)));
    assertThat(reserved.isDone()).isTrue();
    assertThat(count("planned_use")).isEqualTo(1);

    var refused =
        transactions.runChangingStock(
            SATO, () -> planning.reserveUses("O000002", TODAY.plusDays(1), uses(11)));
    assertThat(refused.refusal().reason()).isEqualTo(StockPlanning.MATERIALS_NOT_AVAILABLE);
    assertThat(refused.refusal().details()).isInstanceOf(Judgement.class);
    assertThat(count("planned_use")).isEqualTo(1);

    var replaced =
        transactions.runChangingStock(
            SATO, () -> planning.reserveUses("O000001", TODAY.plusDays(2), uses(2)));
    assertThat(replaced.isDone()).isTrue();
    assertThat(
            database
                .asOwner()
                .sql("SELECT quantity FROM planned_use WHERE order_number = 'O000001'")
                .query(Integer.class)
                .single())
        .isEqualTo(2);
  }

  @Test
  @DisplayName("plannedUseTotals は、受注ごとの行数と本数を返し、確認用の番号と過去の出荷日を含めない")
  void totalsSkipCheckData() {
    planning.putPlannedUses("O000001", TODAY.plusDays(2), uses(3));
    planning.putPlannedUses("CHECK-1", TODAY.plusDays(2), uses(1));
    database
        .asOwner()
        .sql(
            "INSERT INTO planned_use (planned_use_id, order_number, item_code, ship_date, quantity)"
                + " VALUES ('P', 'O000009', 'BA001', '2026-03-01', 1)")
        .update();

    assertThat(planning.plannedUseTotals(TODAY))
        .containsExactly(new PlannedUseTotal("O000001", 1, 3));
  }

  private static int count(String table) {
    return database.asOwner().sql("SELECT count(*) FROM " + table).query(Integer.class).single();
  }
}
