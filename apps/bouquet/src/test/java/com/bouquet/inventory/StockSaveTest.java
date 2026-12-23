package com.bouquet.inventory;

import static com.bouquet.inventory.StockScenes.TODAY;
import static com.bouquet.inventory.StockScenes.arrivals;
import static com.bouquet.inventory.StockScenes.empty;
import static com.bouquet.inventory.StockScenes.formOf;
import static com.bouquet.inventory.StockScenes.input;
import static com.bouquet.inventory.StockScenes.lot;
import static com.bouquet.inventory.StockScenes.lots;
import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.inventory.screen.InventoryScreen;
import com.bouquet.inventory.screen.StockCount;
import com.bouquet.inventory.screen.StockForm;
import com.bouquet.inventory.screen.StockInput;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import com.bouquet.testing.BrokenInsert;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.TestAccounts;
import com.bouquet.testing.TestShop;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** 数えた在庫と入荷予定の保存と読み取りを確かめます（BR24.3〜BR24.6、BR25.2、BR25.3、BR26.1〜BR26.4、BR27.1、BR27.2）。 */
@Tag("u5")
class StockSaveTest extends DatabaseTest {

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

  // ---- 確かめる順番（BR26.4） ----

  @Test
  void 仕入スタッフ以外は_何も確かめる前に断られる() {
    SessionToken clerk = testAccounts.loggedInStaff(Role.ORDER_CLERK);
    SessionToken customer = testAccounts.loggedInCustomer();

    assertThat(inventory.save(clerk, "999", empty(7)))
        .isEqualTo(refused(RefusalReason.ROLE_MISSING));
    assertThat(inventory.save(customer, item, empty(0)))
        .isEqualTo(refused(RefusalReason.STAFF_ONLY));
    assertThat(inventory.save(SessionToken.NONE, item, empty(0)))
        .isEqualTo(refused(RefusalReason.NOT_LOGGED_IN));
    assertThat(inventory.stockForm(clerk, item)).isEqualTo(refused(RefusalReason.ROLE_MISSING));
    assertThat(inventory.counts(clerk)).isEqualTo(refused(RefusalReason.ROLE_MISSING));
    assertThat(inventory.usableUntil(clerk, item, TODAY))
        .isEqualTo(refused(RefusalReason.ROLE_MISSING));
    assertThat(countOf("inventory.item_stock")).isZero();
  }

  @Test
  void ない番号と壊れた番号は_同じ_NOT_FOUND_で_版の確認より先に断る() {
    for (String id : List.of("999999", "abc", "", "0", "-1", "1.5", "99999999999999999999")) {
      assertThat(inventory.save(staff, id, empty(5)))
          .as(id)
          .isEqualTo(refused(RefusalReason.NOT_FOUND));
      assertThat(inventory.stockForm(staff, id)).as(id).isEqualTo(refused(RefusalReason.NOT_FOUND));
      assertThat(inventory.usableUntil(staff, id, TODAY))
          .as(id)
          .isEqualTo(refused(RefusalReason.NOT_FOUND));
    }
  }

  @Test
  void 版が違うときは_入力の誤りより先に断る() {
    inventory.save(staff, item, empty(0));

    Result<StockForm> result = inventory.save(staff, item, input(0, "", List.of(lot("x", "y"))));

    assertThat(result).isEqualTo(refused(RefusalReason.ALREADY_UPDATED));
  }

  @Test
  void 記録のない単品に版_1_で保存すると_ALREADY_UPDATED() {
    assertThat(inventory.save(staff, item, empty(1)))
        .isEqualTo(refused(RefusalReason.ALREADY_UPDATED));
    assertThat(countOf("inventory.item_stock")).isZero();
  }

  @Test
  void 版が数でない_空_負_大きすぎるときも_ALREADY_UPDATED() {
    for (String version : List.of("", "x", "-1", "1.0", "99999999999999999999")) {
      StockInput sent = new StockInput(version, TODAY, List.of(), List.of());

      assertThat(inventory.save(staff, item, sent))
          .as(version)
          .isEqualTo(refused(RefusalReason.ALREADY_UPDATED));
    }
  }

  // ---- 保存と読み取り ----

  @Test
  void 一度も数えていない単品は_版_0_で_数えた日がなく_行もなく_今日は未入力() {
    StockForm form = formOf(inventory.stockForm(staff, item));

    assertThat(form.version()).isZero();
    assertThat(form.countedOn()).isNull();
    assertThat(form.lots()).isEmpty();
    assertThat(form.arrivals()).isEmpty();
    assertThat(form.missingToday()).isTrue();
    assertThat(form.updatedAt()).isNull();
    assertThat(form.updatedByName()).isNull();
    assertThat(form.today()).isEqualTo(LocalDate.parse(TODAY));
  }

  @Test
  void 保存すると_版_1_と更新した日時とスタッフの氏名を記録し_使える最後の日を付けて返す() {
    StockForm form =
        formOf(
            inventory.save(
                staff,
                item,
                input(0, TODAY, List.of(lot("2026-12-19", "28"), lot("2026-12-20", "6")))));

    assertThat(form.version()).isEqualTo(1);
    assertThat(form.countedOn()).isEqualTo(LocalDate.parse(TODAY));
    assertThat(form.missingToday()).isFalse();
    assertThat(form.updatedAt()).isEqualTo(OffsetDateTime.parse("2026-12-21T10:00:00+09:00"));
    assertThat(form.updatedByName()).isEqualTo("例 花子");
    assertThat(form.lots())
        .containsExactly(
            new StockForm.Lot(LocalDate.parse("2026-12-19"), 28, LocalDate.parse("2026-12-24")),
            new StockForm.Lot(LocalDate.parse("2026-12-20"), 6, LocalDate.parse("2026-12-25")));
    assertThat(formOf(inventory.stockForm(staff, item))).isEqualTo(form);
  }

  @Test
  void 行を入荷日の順に並べて返す() {
    StockForm form =
        formOf(
            inventory.save(
                staff,
                item,
                input(0, TODAY, List.of(lot("2026-12-20", "1"), lot("2026-12-18", "2")))));

    assertThat(form.lots())
        .extracting(StockForm.Lot::arrivedOn)
        .containsExactly(LocalDate.parse("2026-12-18"), LocalDate.parse("2026-12-20"));
  }

  @Test
  void 数え直すと_前の行はすべて置き換わり_版が_1_増える() {
    inventory.save(
        staff, item, input(0, TODAY, List.of(lot("2026-12-19", "28"), lot("2026-12-20", "6"))));

    StockForm form =
        formOf(inventory.save(staff, item, input(1, TODAY, List.of(lot("2026-12-18", "3")))));

    assertThat(form.version()).isEqualTo(2);
    assertThat(form.lots())
        .extracting(l -> l.arrivedOn() + ":" + l.quantity())
        .containsExactly("2026-12-18:3");
    assertThat(countOf("inventory.stock_lot")).isEqualTo(1);
  }

  @Test
  void 行が_1_つもない保存と_すべて数量_0_の保存は有効で_0_本から始まる() {
    assertThat(inventory.save(staff, item, empty(0))).isInstanceOf(Result.Ok.class);
    assertThat(inventory.save(staff, item, input(1, TODAY, List.of(lot("2026-12-20", "0")))))
        .isInstanceOf(Result.Ok.class);

    assertThat(formOf(inventory.stockForm(staff, item)).version()).isEqualTo(2);
  }

  @Test
  void 数えた日を前の日に直すと_数えた日より前だった入荷予定が出て_後ろの日に戻すと出なくなり_どちらでも消えない() {
    inventory.save(staff, item, input(0, TODAY, List.of(), arrivals(1)));
    jdbc.update(
        "insert into inventory.expected_arrival (item_id, arrives_on, quantity)"
            + " values (?, date '2026-12-19', 7)",
        Long.parseLong(item));
    assertThat(formOf(inventory.stockForm(staff, item)).arrivals()).hasSize(1);

    StockForm earlier =
        formOf(inventory.save(staff, item, input(1, "2026-12-18", List.of(), List.of())));
    assertThat(earlier.arrivals()).extracting(StockForm.Arrival::quantity).containsExactly(7, 1);

    StockForm later = formOf(inventory.save(staff, item, input(2, TODAY, List.of(), List.of())));
    assertThat(later.arrivals()).extracting(StockForm.Arrival::quantity).containsExactly(1);
    assertThat(countOf("inventory.expected_arrival")).isEqualTo(2);
  }

  @Test
  void 入荷予定は_今日以降なら直せる行で_今日より前なら直せない行として返す() {
    jdbc.update(
        """
        insert into inventory.item_stock
          (item_id, counted_on, version, updated_at, updated_by_staff_id, updated_by_name)
        values (?, date '2026-12-18', 1, timestamptz '2026-12-18T09:00:00+09:00', 1, '例 花子')
        """,
        Long.parseLong(item));
    for (String date : List.of("2026-12-18", "2026-12-20", "2026-12-21", "2026-12-22")) {
      jdbc.update(
          "insert into inventory.expected_arrival (item_id, arrives_on, quantity)"
              + " values (?, ?::date, 1)",
          Long.parseLong(item),
          date);
    }

    StockForm form = formOf(inventory.stockForm(staff, item));

    assertThat(form.arrivals())
        .extracting(a -> a.arrivesOn() + ":" + a.editable())
        .containsExactly(
            "2026-12-18:false", "2026-12-20:false", "2026-12-21:true", "2026-12-22:true");
  }

  @Test
  void 数えた日が今日でなければ_今日は未入力を返し_今日なら返さない() {
    inventory.save(staff, item, input(0, "2026-12-20", List.of()));
    assertThat(formOf(inventory.stockForm(staff, item)).missingToday()).isTrue();

    inventory.save(staff, item, input(1, TODAY, List.of()));
    assertThat(formOf(inventory.stockForm(staff, item)).missingToday()).isFalse();

    testClock.set(OffsetDateTime.parse("2026-12-22T00:00:00+09:00"));
    SessionToken nextDay = testAccounts.loggedInStaff(Role.PURCHASER);
    assertThat(formOf(inventory.stockForm(nextDay, item)).missingToday()).isTrue();
  }

  @Test
  void 使える最後の日は_保存せず_開くたびに今の品質維持日数で求め直す() {
    inventory.save(staff, item, input(0, TODAY, List.of(lot("2026-12-18", "5"))));
    assertThat(formOf(inventory.stockForm(staff, item)).lots().getFirst().usableUntil())
        .isEqualTo(LocalDate.parse("2026-12-23"));

    jdbc.update("update catalog.item set shelf_life_days = 10");

    assertThat(formOf(inventory.stockForm(staff, item)).lots().getFirst().usableUntil())
        .isEqualTo(LocalDate.parse("2026-12-28"));
  }

  @Test
  void 使える最後の日を求める入口は_入荷日から単品の日数を足した日を返し_誤りは断る() {
    assertThat(inventory.usableUntil(staff, item, "2026-12-16"))
        .isEqualTo(Result.ok(LocalDate.parse("2026-12-21")));
    assertThat(inventory.usableUntil(staff, item, "")).isInstanceOf(Result.Refused.class);
    assertThat(((Result.Refused<LocalDate>) inventory.usableUntil(staff, item, "あ")).reason())
        .isEqualTo(RefusalReason.INVALID_INPUT);
  }

  // ---- 数えた単品の一覧 ----

  @Test
  void 数えた単品の一覧は_数えた日と今日は未入力の印を返し_数えていない単品は含まない() {
    long second = shop.item("白バラ");
    shop.item("黄バラ");
    inventory.save(staff, item, empty(0));
    inventory.save(staff, String.valueOf(second), input(0, "2026-12-20", List.of()));

    assertThat(((Result.Ok<List<StockCount>>) inventory.counts(staff)).value())
        .containsExactly(
            new StockCount(Long.parseLong(item), LocalDate.parse(TODAY), false),
            new StockCount(second, LocalDate.parse("2026-12-20"), true));
  }

  @Test
  void 単品の一覧と選んだ単品の読み取りは_単品が増えても_問い合わせの回数が増えない() {
    inventory.save(staff, item, input(0, TODAY, lots(2)));
    int before = queryCounter.countDuring(() -> inventory.counts(staff));
    int formBefore = queryCounter.countDuring(() -> inventory.stockForm(staff, item));
    for (int i = 0; i < 100; i++) {
      long id = shop.item("単品 " + i);
      inventory.save(staff, String.valueOf(id), input(0, TODAY, List.of()));
    }
    inventory.save(staff, item, input(1, TODAY, lots(30)));

    assertThat(queryCounter.countDuring(() -> inventory.counts(staff))).isEqualTo(before);
    assertThat(queryCounter.countDuring(() -> inventory.stockForm(staff, item)))
        .isEqualTo(formBefore);
  }

  // ---- 同じ操作で入る範囲（NFR8.42） ----

  @Test
  void 保存の途中で失敗すると_故障になり_何も変わらない() {
    inventory.save(staff, item, input(0, TODAY, List.of(lot("2026-12-20", "4")), arrivals(1)));
    List<String> before = dump();

    try (var _ = new BrokenInsert(jdbc, "inventory.stock_lot", "new.quantity = 77")) {
      Result<StockForm> result =
          inventory.save(staff, item, input(1, TODAY, List.of(lot("2026-12-19", "77"))));

      assertThat(result).isInstanceOf(Result.Failed.class);
    }

    assertThat(dump()).isEqualTo(before);
    assertThat(connectionsInUse()).isZero();
  }

  @Test
  void 別々の単品の保存は_互いに影響しない() {
    String other = String.valueOf(shop.item("白バラ"));

    inventory.save(staff, item, input(0, TODAY, List.of(lot("2026-12-20", "1"))));
    inventory.save(staff, other, input(0, TODAY, List.of(lot("2026-12-19", "2"))));

    assertThat(formOf(inventory.stockForm(staff, item)).lots()).hasSize(1);
    assertThat(formOf(inventory.stockForm(staff, other)).lots().getFirst().quantity()).isEqualTo(2);
  }

  private static <T> Result<T> refused(RefusalReason reason) {
    return Result.refused(reason);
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
