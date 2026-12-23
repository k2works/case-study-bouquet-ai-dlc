package com.bouquet.inventory;

import static com.bouquet.inventory.StockScenes.TODAY;
import static com.bouquet.inventory.StockScenes.arrival;
import static com.bouquet.inventory.StockScenes.arrivals;
import static com.bouquet.inventory.StockScenes.deleting;
import static com.bouquet.inventory.StockScenes.error;
import static com.bouquet.inventory.StockScenes.errorsOf;
import static com.bouquet.inventory.StockScenes.formOf;
import static com.bouquet.inventory.StockScenes.input;
import static com.bouquet.inventory.StockScenes.lot;
import static com.bouquet.inventory.StockScenes.lots;
import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.inventory.screen.InventoryScreen;
import com.bouquet.inventory.screen.StockForm;
import com.bouquet.inventory.screen.StockInput;
import com.bouquet.shared.FieldReason;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.TestAccounts;
import com.bouquet.testing.TestShop;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** 数えた在庫と入荷予定の入力の検査を確かめます（BR24.1、BR24.2、BR25.1、BR25.2、NFR8.45、NFR8.46、AC1.2.2）。 */
@Tag("u5")
class StockInputRulesTest extends DatabaseTest {

  @Autowired private InventoryScreen inventory;
  @Autowired private TestAccounts testAccounts;
  @Autowired private TestShop shop;

  private SessionToken staff;
  private String item;

  @BeforeEach
  void 仕入スタッフがログインし_単品を_1_つ作る() {
    staff = testAccounts.loggedInStaff(Role.PURCHASER);
    item = String.valueOf(shop.item("赤バラ"));
  }

  // ---- 数えた日 ----

  @Test
  void 数えた日が空なら_EMPTY_形が違えば_FORMAT_存在しない日も_FORMAT() {
    assertThat(errorsOf(inventory.save(staff, item, input(0, "", List.of()))))
        .containsExactly(error("countedOn", null, FieldReason.EMPTY));
    assertThat(errorsOf(inventory.save(staff, item, input(0, "2026/12/21", List.of()))))
        .containsExactly(error("countedOn", null, FieldReason.FORMAT));
    assertThat(errorsOf(inventory.save(staff, item, input(0, "2026-02-30", List.of()))))
        .containsExactly(error("countedOn", null, FieldReason.FORMAT));
  }

  @Test
  void 数えた日が明日以降なら_TOO_LATE_で_detail_に今日を入れ_今日は通る() {
    assertThat(errorsOf(inventory.save(staff, item, input(0, "2026-12-22", List.of()))))
        .containsExactly(error("countedOn", null, FieldReason.TOO_LATE, TODAY));

    assertThat(inventory.save(staff, item, input(0, TODAY, List.of())))
        .isInstanceOf(Result.Ok.class);
  }

  @Test
  void 数えた日が前の日でも通り_前の数えた日より前にもできる() {
    inventory.save(staff, item, input(0, TODAY, List.of()));

    assertThat(inventory.save(staff, item, input(1, "2026-12-01", List.of())))
        .isInstanceOf(Result.Ok.class);
  }

  // ---- 在庫の行 ----

  @Test
  void 入荷日が空なら_EMPTY_形が違えば_FORMAT_で_行の番号が付く() {
    List<StockInput.Lot> rows = List.of(lot("2026-12-20", "1"), lot("", "1"), lot("12/19", "1"));

    assertThat(errorsOf(inventory.save(staff, item, input(0, TODAY, rows))))
        .containsExactlyInAnyOrder(
            error("lotArrivedOn", 1, FieldReason.EMPTY),
            error("lotArrivedOn", 2, FieldReason.FORMAT));
  }

  @Test
  void 入荷日が数えた日以降なら_TOO_LATE_で_detail_に数えた日の前日を入れる() {
    List<StockInput.Lot> rows = List.of(lot("2026-12-21", "1"), lot("2026-12-22", "1"));

    assertThat(errorsOf(inventory.save(staff, item, input(0, TODAY, rows))))
        .containsExactlyInAnyOrder(
            error("lotArrivedOn", 0, FieldReason.TOO_LATE, "2026-12-20"),
            error("lotArrivedOn", 1, FieldReason.TOO_LATE, "2026-12-20"));
  }

  @Test
  void 数えた日の前日の入荷日は通る() {
    assertThat(inventory.save(staff, item, input(0, TODAY, List.of(lot("2026-12-20", "1")))))
        .isInstanceOf(Result.Ok.class);
  }

  @Test
  void 同じ入荷日が重なると_2_行目以降に_DUPLICATE() {
    List<StockInput.Lot> rows =
        List.of(lot("2026-12-20", "1"), lot("2026-12-19", "1"), lot("2026-12-20", "2"));

    assertThat(errorsOf(inventory.save(staff, item, input(0, TODAY, rows))))
        .containsExactly(error("lotArrivedOn", 2, FieldReason.DUPLICATE));
  }

  @Test
  void 数量は_空_EMPTY_整数でないと_FORMAT_負の数と大きすぎる数は_OUT_OF_RANGE() {
    List<StockInput.Lot> rows =
        List.of(
            lot("2026-12-20", ""),
            lot("2026-12-19", "あ"),
            lot("2026-12-18", "-1"),
            lot("2026-12-17", "10000"),
            lot("2026-12-16", "1.5"));

    assertThat(errorsOf(inventory.save(staff, item, input(0, TODAY, rows))))
        .containsExactlyInAnyOrder(
            error("lotQuantity", 0, FieldReason.EMPTY),
            error("lotQuantity", 1, FieldReason.FORMAT),
            error("lotQuantity", 2, FieldReason.OUT_OF_RANGE),
            error("lotQuantity", 3, FieldReason.OUT_OF_RANGE, "9999"),
            error("lotQuantity", 4, FieldReason.FORMAT));
  }

  @Test
  void 数量_0_と_9999_は通る() {
    List<StockInput.Lot> rows = List.of(lot("2026-12-20", "0"), lot("2026-12-19", "9999"));

    assertThat(inventory.save(staff, item, input(0, TODAY, rows))).isInstanceOf(Result.Ok.class);
  }

  @Test
  void 行は_50_行まで通り_51_行目に_OUT_OF_RANGE_と_detail_50() {
    assertThat(inventory.save(staff, item, input(0, TODAY, lots(50))))
        .isInstanceOf(Result.Ok.class);

    assertThat(errorsOf(inventory.save(staff, item, input(1, TODAY, lots(51)))))
        .containsExactly(error("lotArrivedOn", 50, FieldReason.OUT_OF_RANGE, "50"));
  }

  @Test
  void 使える最後の日が数えた日より前の行は_OUT_OF_RANGE_で_detail_に使える最後の日を入れる() {
    // 品質維持日数 5 日。12 月 15 日に入荷すると、使える最後の日は 12 月 20 日で、数えた日（12 月 21 日）より前
    assertThat(
            errorsOf(inventory.save(staff, item, input(0, TODAY, List.of(lot("2026-12-15", "3"))))))
        .containsExactly(error("lotArrivedOn", 0, FieldReason.OUT_OF_RANGE, "2026-12-20"));
  }

  @Test
  void 使える最後の日が数えた日の当日の行は通る() {
    // 12 月 16 日に入荷すると、使える最後の日は 12 月 21 日
    assertThat(inventory.save(staff, item, input(0, TODAY, List.of(lot("2026-12-16", "3")))))
        .isInstanceOf(Result.Ok.class);
  }

  @Test
  void 数量_0_の行は_使える最後の日を過ぎていても通る() {
    assertThat(inventory.save(staff, item, input(0, TODAY, List.of(lot("2026-12-01", "0")))))
        .isInstanceOf(Result.Ok.class);
  }

  @Test
  void 数量が誤りの行は_使える最後の日を調べない() {
    assertThat(
            errorsOf(inventory.save(staff, item, input(0, TODAY, List.of(lot("2026-12-01", "x"))))))
        .containsExactly(error("lotQuantity", 0, FieldReason.FORMAT));
  }

  @Test
  void 品質維持日数を変えた後の保存は_今の日数で調べる() {
    inventory.save(staff, item, input(0, TODAY, List.of(lot("2026-12-16", "3"))));
    jdbc.update("update catalog.item set shelf_life_days = 3");

    assertThat(
            errorsOf(inventory.save(staff, item, input(1, TODAY, List.of(lot("2026-12-16", "3"))))))
        .containsExactly(error("lotArrivedOn", 0, FieldReason.OUT_OF_RANGE, "2026-12-19"));
    assertThat(inventory.save(staff, item, input(1, TODAY, List.of(lot("2026-12-16", "0")))))
        .isInstanceOf(Result.Ok.class);
  }

  @Test
  void 数えた日が誤りのときは_数えた日に頼る検査をせず_ほかの誤りは返す() {
    List<StockInput.Lot> rows =
        List.of(lot("2026-12-21", "1"), lot("2026-12-01", "3"), lot("", "x"));

    assertThat(errorsOf(inventory.save(staff, item, input(0, "", rows))))
        .containsExactlyInAnyOrder(
            error("countedOn", null, FieldReason.EMPTY),
            error("lotArrivedOn", 2, FieldReason.EMPTY),
            error("lotQuantity", 2, FieldReason.FORMAT));
  }

  @Test
  void 複数の欄の誤りは_まとめてすべて返す() {
    List<StockInput.Lot> rows = List.of(lot("2026-12-20", "-5"), lot("2026-12-20", "1"));
    List<StockInput.Arrival> expected = List.of(arrival("2026-12-20", "0"));

    assertThat(errorsOf(inventory.save(staff, item, input(0, "2026-12-30", rows, expected))))
        .containsExactlyInAnyOrder(
            error("countedOn", null, FieldReason.TOO_LATE, TODAY),
            error("lotQuantity", 0, FieldReason.OUT_OF_RANGE),
            error("lotArrivedOn", 1, FieldReason.DUPLICATE),
            error("arrivalDate", 0, FieldReason.TOO_EARLY, TODAY),
            error("arrivalQuantity", 0, FieldReason.OUT_OF_RANGE));
  }

  // ---- 入荷予定 ----

  @Test
  void 入荷する日が空なら_EMPTY_形が違えば_FORMAT_昨日以前は_TOO_EARLY_で_detail_に今日を入れる() {
    List<StockInput.Arrival> rows =
        List.of(arrival("", "1"), arrival("12/22", "1"), arrival("2026-12-20", "1"));

    assertThat(errorsOf(inventory.save(staff, item, input(0, TODAY, List.of(), rows))))
        .containsExactlyInAnyOrder(
            error("arrivalDate", 0, FieldReason.EMPTY),
            error("arrivalDate", 1, FieldReason.FORMAT),
            error("arrivalDate", 2, FieldReason.TOO_EARLY, TODAY));
  }

  @Test
  void 今日の入荷予定は通り_同じ日に複数の件を持てる() {
    List<StockInput.Arrival> rows =
        List.of(arrival(TODAY, "10"), arrival(TODAY, "5"), arrival("2026-12-23", "1"));

    StockForm form = formOf(inventory.save(staff, item, input(0, TODAY, List.of(), rows)));

    assertThat(form.arrivals()).hasSize(3);
    assertThat(form.arrivals()).extracting(StockForm.Arrival::quantity).containsExactly(10, 5, 1);
  }

  @Test
  void 入荷予定の数量は_1_以上で_0_以下は_OUT_OF_RANGE_整数でないと_FORMAT() {
    List<StockInput.Arrival> rows =
        List.of(
            arrival("2026-12-22", "0"), arrival("2026-12-22", "-3"), arrival("2026-12-22", "a"));

    assertThat(errorsOf(inventory.save(staff, item, input(0, TODAY, List.of(), rows))))
        .containsExactlyInAnyOrder(
            error("arrivalQuantity", 0, FieldReason.OUT_OF_RANGE),
            error("arrivalQuantity", 1, FieldReason.OUT_OF_RANGE),
            error("arrivalQuantity", 2, FieldReason.FORMAT));
  }

  @Test
  void 入荷予定は_50_件まで通り_51_件目に_OUT_OF_RANGE_と_detail_50() {
    assertThat(inventory.save(staff, item, input(0, TODAY, List.of(), arrivals(50))))
        .isInstanceOf(Result.Ok.class);

    List<StockInput.Arrival> fifty = new ArrayList<>(existing(50));
    fifty.add(arrival("2026-12-30", "1"));

    assertThat(errorsOf(inventory.save(staff, item, input(1, TODAY, List.of(), fifty))))
        .containsExactly(error("arrivalDate", 50, FieldReason.OUT_OF_RANGE, "50"));
  }

  @Test
  void 削除する件は_件数に数えず_削除と追加を同時にできる() {
    inventory.save(staff, item, input(0, TODAY, List.of(), arrivals(50)));
    List<StockInput.Arrival> rows = new ArrayList<>(existing(50));
    rows.set(0, deleting(ids().getFirst()));
    rows.add(arrival("2026-12-30", "1"));

    StockForm form = formOf(inventory.save(staff, item, input(1, TODAY, List.of(), rows)));

    assertThat(form.arrivals()).hasSize(50);
  }

  @Test
  void 入荷予定を修正し_削除でき_入力にない件は消えずに残る() {
    inventory.save(staff, item, input(0, TODAY, List.of(), arrivals(3)));
    List<Long> ids = ids();

    StockForm form =
        formOf(
            inventory.save(
                staff,
                item,
                input(
                    1,
                    TODAY,
                    List.of(),
                    List.of(arrival(ids.get(0), "2026-12-25", "20"), deleting(ids.get(1))))));

    assertThat(form.arrivals())
        .extracting(a -> a.arrivalId() + ":" + a.arrivesOn() + ":" + a.quantity())
        .containsExactlyInAnyOrder(ids.get(0) + ":2026-12-25:20", ids.get(2) + ":2026-12-23:1");
  }

  @Test
  void 今日より前の件は_直せず_消せず_送られても変えずに保存する() {
    long past = insertPastArrival("2026-12-19", 7);

    Result<StockForm> result =
        inventory.save(
            staff,
            item,
            input(1, "2026-12-18", List.of(), List.of(arrival(past, "2026-12-30", "99"))));
    Result<StockForm> deleted =
        inventory.save(staff, item, input(2, "2026-12-18", List.of(), List.of(deleting(past))));

    assertThat(result).isInstanceOf(Result.Ok.class);
    assertThat(deleted).isInstanceOf(Result.Ok.class);
    assertThat(
            jdbc.queryForList(
                "select arrives_on || ':' || quantity from inventory.expected_arrival",
                String.class))
        .containsExactly("2026-12-19:7");
    assertThat(formOf(deleted).arrivals())
        .singleElement()
        .satisfies(a -> assertThat(a.editable()).isFalse());
  }

  @Test
  void 件の番号が壊れている_ない_ほかの単品の件のときは_その行に_FORMAT() {
    String other = String.valueOf(shop.item("白バラ"));
    inventory.save(staff, other, input(0, TODAY, List.of(), List.of(arrival("2026-12-23", "4"))));
    long theirs =
        jdbc.queryForObject(
            "select arrival_id from inventory.expected_arrival where item_id = " + other,
            Long.class);
    List<StockInput.Arrival> rows =
        List.of(
            new StockInput.Arrival("abc", "2026-12-23", "1", false),
            new StockInput.Arrival("999999", "2026-12-23", "1", false),
            arrival(theirs, "2026-12-24", "9"),
            deleting(theirs));

    assertThat(errorsOf(inventory.save(staff, item, input(0, TODAY, List.of(), rows))))
        .containsExactlyInAnyOrder(
            error("arrivalId", 0, FieldReason.FORMAT),
            error("arrivalId", 1, FieldReason.FORMAT),
            error("arrivalId", 2, FieldReason.FORMAT),
            error("arrivalId", 3, FieldReason.FORMAT));
    assertThat(
            jdbc.queryForList(
                "select arrives_on || ':' || quantity from inventory.expected_arrival",
                String.class))
        .containsExactly("2026-12-23:4");
  }

  @Test
  void 数えた日を前の日に直して_数えた日以降の入荷予定が_50_件を超えるときは_数えた日で断る() {
    // 数えた日 12 月 21 日。12 月 20 日の件が 5 件、12 月 21 日以降の件が 50 件
    inventory.save(staff, item, input(0, TODAY, List.of(), arrivals(50)));
    for (int i = 0; i < 5; i++) {
      jdbc.update(
          "insert into inventory.expected_arrival (item_id, arrives_on, quantity)"
              + " values (?, date '2026-12-20', 1)",
          Long.parseLong(item));
    }

    assertThat(
            errorsOf(inventory.save(staff, item, input(1, "2026-12-20", List.of(), existing(50)))))
        .containsExactly(error("countedOn", null, FieldReason.OUT_OF_RANGE, "50"));
    assertThat(countOf("inventory.expected_arrival")).isEqualTo(55);
  }

  @Test
  void 数えた日より前の件は_50_件の数に入らず_消えずに残る() {
    inventory.save(staff, item, input(0, TODAY, List.of(), arrivals(50)));
    for (int i = 0; i < 5; i++) {
      jdbc.update(
          "insert into inventory.expected_arrival (item_id, arrives_on, quantity)"
              + " values (?, date '2026-12-20', 1)",
          Long.parseLong(item));
    }

    StockForm form = formOf(inventory.save(staff, item, input(1, TODAY, List.of(), existing(50))));

    assertThat(form.arrivals()).hasSize(50);
    assertThat(countOf("inventory.expected_arrival")).isEqualTo(55);
  }

  @Test
  void 入荷予定だけの保存はできない() {
    assertThat(errorsOf(inventory.save(staff, item, input(0, "", List.of(), arrivals(1)))))
        .containsExactly(error("countedOn", null, FieldReason.EMPTY));
  }

  @Test
  void 断られたとき_記録も行も入荷予定も変わらない() {
    inventory.save(staff, item, input(0, TODAY, List.of(lot("2026-12-20", "3")), arrivals(2)));
    List<String> before = dump();

    Result<StockForm> refused =
        inventory.save(
            staff,
            item,
            input(
                1,
                TODAY,
                List.of(lot("2026-12-19", "9"), lot("2026-12-19", "1")),
                List.of(arrival("2026-12-20", "1"))));

    assertThat(refused).isInstanceOf(Result.Refused.class);
    assertThat(((Result.Refused<StockForm>) refused).reason())
        .isEqualTo(RefusalReason.INVALID_INPUT);
    assertThat(dump()).isEqualTo(before);
  }

  private List<Long> ids() {
    return jdbc.queryForList(
        "select arrival_id from inventory.expected_arrival where item_id = ? order by arrival_id",
        Long.class,
        Long.parseLong(item));
  }

  /** 保存済みの、今日以降の件を、そのまま送り直す行です。 */
  private List<StockInput.Arrival> existing(int count) {
    return jdbc
        .query(
            """
            select arrival_id, arrives_on, quantity from inventory.expected_arrival
            where item_id = ? and arrives_on >= date '2026-12-21' order by arrival_id limit ?
            """,
            (row, i) ->
                arrival(
                    row.getLong("arrival_id"),
                    row.getString("arrives_on"),
                    String.valueOf(row.getInt("quantity"))),
            Long.parseLong(item),
            count)
        .stream()
        .toList();
  }

  private long insertPastArrival(String arrivesOn, int quantity) {
    jdbc.update(
        """
        insert into inventory.item_stock
          (item_id, counted_on, version, updated_at, updated_by_staff_id, updated_by_name)
        values (?, date '2026-12-18', 1, ?, 1, '例 花子')
        """,
        Long.parseLong(item),
        OffsetDateTime.parse("2026-12-18T09:00:00+09:00"));
    return jdbc.queryForObject(
        """
        insert into inventory.expected_arrival (item_id, arrives_on, quantity)
        values (?, ?::date, ?) returning arrival_id
        """,
        Long.class,
        Long.parseLong(item),
        arrivesOn,
        quantity);
  }

  private List<String> dump() {
    List<String> rows = new ArrayList<>();
    for (String table : List.of("item_stock", "stock_lot", "expected_arrival")) {
      rows.addAll(
          jdbc.queryForList(
              "select to_jsonb(t)::text from inventory." + table + " t order by 1", String.class));
    }
    return rows;
  }
}
