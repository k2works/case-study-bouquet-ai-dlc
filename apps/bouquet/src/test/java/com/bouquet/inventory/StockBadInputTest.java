package com.bouquet.inventory;

import static com.bouquet.inventory.StockScenes.TODAY;
import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.inventory.screen.InventoryScreen;
import com.bouquet.inventory.screen.StockForm;
import com.bouquet.inventory.screen.StockInput;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.TestAccounts;
import com.bouquet.testing.TestShop;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** 画面を通さずに送られた悪い値でも、故障にならず、何も保存しないことを確かめます（NFR5.31、NFR5.33）。 */
@Tag("u5")
class StockBadInputTest extends DatabaseTest {

  private static final String LONG_TEXT = "あ".repeat(10_000);
  private static final String HUGE_NUMBER = "9".repeat(40);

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

  @Test
  void 長すぎる文字_負の数_巨大な数_制御文字_null_を入れても_入力の誤りで断り_何も保存しない() {
    List<StockInput> bad =
        List.of(
            new StockInput("0", LONG_TEXT, List.of(), List.of()),
            new StockInput(
                "0", TODAY, List.of(new StockInput.Lot(LONG_TEXT, LONG_TEXT)), List.of()),
            new StockInput(
                "0", TODAY, List.of(new StockInput.Lot("2026-12-20", HUGE_NUMBER)), List.of()),
            new StockInput(
                "0",
                TODAY,
                List.of(new StockInput.Lot("2026-12-20", "-" + HUGE_NUMBER)),
                List.of()),
            new StockInput(
                "0", TODAY, List.of(new StockInput.Lot("2026-12-20\u0000", "1\n2")), List.of()),
            new StockInput("0", TODAY, List.of(new StockInput.Lot(null, null)), List.of()),
            new StockInput(
                "0",
                TODAY,
                List.of(),
                List.of(new StockInput.Arrival(LONG_TEXT, LONG_TEXT, LONG_TEXT, false))),
            new StockInput(
                "0",
                TODAY,
                List.of(),
                List.of(new StockInput.Arrival("-1", "2026-12-22", HUGE_NUMBER, false))),
            new StockInput(
                "0",
                TODAY,
                List.of(),
                List.of(new StockInput.Arrival(HUGE_NUMBER, "0000-01-01", "-0", true))),
            new StockInput(
                "0", TODAY, List.of(), List.of(new StockInput.Arrival(null, null, null, false))),
            new StockInput("0", "9999-12-31", List.of(), List.of()),
            new StockInput("0", "-2026-12-21", List.of(), List.of()),
            new StockInput(null, null, null, null));

    for (StockInput input : bad) {
      Result<StockForm> result = inventory.save(staff, item, input);

      assertThat(result).isInstanceOf(Result.Refused.class);
      assertThat(((Result.Refused<StockForm>) result).reason())
          .isIn(RefusalReason.INVALID_INPUT, RefusalReason.ALREADY_UPDATED);
    }
    assertThat(countOf("inventory.item_stock")).isZero();
    assertThat(countOf("inventory.stock_lot")).isZero();
    assertThat(countOf("inventory.expected_arrival")).isZero();
  }

  @Test
  void 行が非常に多い入力も_故障にならず_上限の誤りで断る() {
    List<StockInput.Lot> lots = new ArrayList<>();
    for (int i = 0; i < 2000; i++) {
      lots.add(new StockInput.Lot("2026-12-20", "1"));
    }

    Result<StockForm> result =
        inventory.save(staff, item, new StockInput("0", TODAY, lots, List.of()));

    assertThat(result).isInstanceOf(Result.Refused.class);
    assertThat(countOf("inventory.item_stock")).isZero();
  }

  @Test
  void 使える最後の日を求める入口も_悪い日付で故障にならない() {
    for (String date : List.of(LONG_TEXT, "0000-01-01", "2026-13-01", "\u0000", HUGE_NUMBER)) {
      Result<?> result = inventory.usableUntil(staff, item, date);

      assertThat(result).isInstanceOf(Result.Refused.class);
    }
  }
}
