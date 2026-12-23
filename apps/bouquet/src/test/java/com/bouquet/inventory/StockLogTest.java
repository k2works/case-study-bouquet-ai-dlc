package com.bouquet.inventory;

import static com.bouquet.inventory.StockScenes.TODAY;
import static com.bouquet.inventory.StockScenes.arrival;
import static com.bouquet.inventory.StockScenes.deleting;
import static com.bouquet.inventory.StockScenes.empty;
import static com.bouquet.inventory.StockScenes.input;
import static com.bouquet.inventory.StockScenes.lot;
import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.inventory.screen.InventoryScreen;
import com.bouquet.shared.Result;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import com.bouquet.testing.BrokenInsert;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.TestAccounts;
import com.bouquet.testing.TestShop;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** 在庫と入荷予定の保存のログを確かめます（NFR10.19〜NFR10.21、NFR6.15）。 */
@Tag("u5")
@ExtendWith(OutputCaptureExtension.class)
class StockLogTest extends DatabaseTest {

  @Autowired private InventoryScreen inventory;
  @Autowired private TestAccounts testAccounts;
  @Autowired private TestShop shop;

  private SessionToken staff;
  private String item;

  @BeforeEach
  void 仕入スタッフがログインし_単品を_1_つ作る() {
    staff = testAccounts.loggedInStaff(Role.PURCHASER);
    item = String.valueOf(shop.item("himitsu 赤バラ"));
  }

  @Test
  void 保存できたとき_単品と数えた日と行の数と数量の合計と入荷予定の件数とスタッフの番号を_1_行だけ残す(CapturedOutput output) {
    inventory.save(
        staff,
        item,
        input(
            0,
            TODAY,
            List.of(lot("2026-12-19", "28"), lot("2026-12-20", "6")),
            List.of(arrival("2026-12-22", "20"), arrival("2026-12-23", "10"))));
    long first =
        jdbc.queryForObject("select min(arrival_id) from inventory.expected_arrival", Long.class);
    long second =
        jdbc.queryForObject("select max(arrival_id) from inventory.expected_arrival", Long.class);

    inventory.save(
        staff,
        item,
        input(
            1,
            TODAY,
            List.of(lot("2026-12-18", "3")),
            List.of(
                arrival(first, "2026-12-22", "20"), deleting(second), arrival("2026-12-30", "5"))));

    assertThat(lines(output, "inventory.stock.saved"))
        .containsExactly(
            "kind=change operation=inventory.stock.saved target=item:"
                + item
                + " countedOn=2026-12-21 lots=2 quantity=34 arrivalsAdded=2 arrivalsChanged=0"
                + " arrivalsDeleted=0 staff=1",
            "kind=change operation=inventory.stock.saved target=item:"
                + item
                + " countedOn=2026-12-21 lots=1 quantity=3 arrivalsAdded=1 arrivalsChanged=0"
                + " arrivalsDeleted=1 staff=1");
    assertThat(lines(output, "inventory.stock.conflicted")).isEmpty();
  }

  @Test
  void 変えていない件は_修正に数えず_日付か数量を変えた件だけを数える(CapturedOutput output) {
    inventory.save(
        staff,
        item,
        input(
            0,
            TODAY,
            List.of(),
            List.of(arrival("2026-12-22", "20"), arrival("2026-12-23", "10"))));
    long first =
        jdbc.queryForObject("select min(arrival_id) from inventory.expected_arrival", Long.class);
    long second =
        jdbc.queryForObject("select max(arrival_id) from inventory.expected_arrival", Long.class);

    inventory.save(
        staff,
        item,
        input(
            1,
            TODAY,
            List.of(),
            List.of(arrival(first, "2026-12-22", "20"), arrival(second, "2026-12-24", "10"))));

    assertThat(lines(output, "inventory.stock.saved"))
        .last()
        .asString()
        .contains("arrivalsAdded=0 arrivalsChanged=1 arrivalsDeleted=0");
  }

  @Test
  void 先に更新されていたとき_成功とは別の行を_単品とスタッフの番号だけで残す(CapturedOutput output) {
    inventory.save(staff, item, empty(0));

    assertThat(inventory.save(staff, item, empty(0))).isInstanceOf(Result.Refused.class);

    assertThat(lines(output, "inventory.stock.conflicted"))
        .containsExactly(
            "kind=change operation=inventory.stock.conflicted target=item:" + item + " staff=1");
    assertThat(lines(output, "inventory.stock.saved")).hasSize(1);
  }

  @Test
  void 入力の誤り_権限の断り_ない単品_故障では_保存の行も_先に更新された行も残さない(CapturedOutput output) {
    SessionToken clerk = testAccounts.loggedInStaff(Role.ORDER_CLERK);

    inventory.save(staff, item, input(0, "", List.of()));
    inventory.save(clerk, item, empty(0));
    inventory.save(staff, "999999", empty(0));
    try (var _ = new BrokenInsert(jdbc, "inventory.item_stock", "true")) {
      assertThat(inventory.save(staff, item, empty(0))).isInstanceOf(Result.Failed.class);
    }

    assertThat(lines(output, "inventory.stock.saved")).isEmpty();
    assertThat(lines(output, "inventory.stock.conflicted")).isEmpty();
    assertThat(output).contains("kind=refusal operation=inventory.save reason=INVALID_INPUT");
    assertThat(output).contains("kind=fault operation=inventory.save");
  }

  @Test
  void ログに_スタッフの氏名と単品の名前と入力した値は出ない(CapturedOutput output) {
    inventory.save(staff, item, input(0, TODAY, List.of(lot("2026-12-20", "4242"))));
    inventory.save(staff, item, input(0, TODAY, List.of(lot("2026-12-20", "4242"))));
    inventory.save(staff, item, input(1, "zzz-bad-date", List.of(lot("2026-12-20", "7777"))));

    assertThat(output).doesNotContain("himitsu", "例 花子", "@example.com", "zzz-bad-date", "7777");
  }

  private static List<String> lines(CapturedOutput output, String operation) {
    return Arrays.stream(output.getAll().split("\n"))
        .map(line -> line.substring(Math.max(0, line.indexOf("kind="))))
        .filter(line -> line.startsWith("kind=change") && line.contains("operation=" + operation))
        .toList();
  }
}
