package com.bouquet;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.bouquet.shared.Role;
import com.microsoft.playwright.Page;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * 在庫と入荷予定（S-06）を、画面から通します（AC4.1.1〜AC4.1.5、AC4.2.1、AC4.2.2、AC4.2.4、AC4.3.1、AC4.3.2、NFR2.20）。
 *
 * <p>今日は 2026/12/21 です。
 */
@Tag("u5")
class StockEntryTest extends BrowserTest {

  @Test
  void 在庫と入荷予定を入れて保存し_入荷予定を直して_削除できる() {
    shop.item("赤バラ");
    Page page = purchaser();
    page.navigate("/staff/inventory");
    assertThat(page.getByTestId("stock-item").first()).containsText("今日は未入力");
    page.getByTestId("stock-item")
        .first()
        .getByRole(com.microsoft.playwright.options.AriaRole.LINK)
        .click();
    assertThat(page.locator("h2").first()).hasText("赤バラ");
    assertThat(page.getByTestId("missing-today")).isVisible();

    page.getByTestId("countedOn").fill("2026-12-21");
    page.getByTestId("add-lot").click();
    row(page, "lot-row", 0).getByTestId("lotArrivedOn").fill("2026-12-18");
    row(page, "lot-row", 0).getByTestId("lotQuantity").fill("30");
    page.getByTestId("add-arrival").click();
    row(page, "arrival-row", 0).getByTestId("arrivalDate").fill("2026-12-25");
    row(page, "arrival-row", 0).getByTestId("arrivalQuantity").fill("10");
    page.getByTestId("save").click();

    assertThat(page.getByTestId("saved")).hasText("保存しました。");
    assertThat(page.getByTestId("missing-today")).hasCount(0);
    assertThat(page.getByTestId("lot-row")).hasCount(1);
    assertThat(page.getByTestId("usable-until")).hasText("2026/12/23（水）");
    assertThat(page.getByTestId("stock-item").first()).not().containsText("今日は未入力");

    row(page, "arrival-row", 0).getByTestId("arrivalQuantity").fill("15");
    page.getByTestId("save").click();
    assertThat(row(page, "arrival-row", 0).getByTestId("arrivalQuantity")).hasValue("15");

    row(page, "arrival-row", 0).getByTestId("delete-arrival").check();
    page.getByTestId("save").click();
    assertThat(page.getByTestId("arrival-row")).hasCount(0);
    assertThat(page.getByTestId("lot-row")).hasCount(1);
  }

  @Test
  void 入荷日を入れると使える最後の日がその場で出て_過ぎている行は保存できない() {
    shop.item("赤バラ");
    Page page = purchaser();
    page.navigate("/staff/inventory/1");
    page.getByTestId("add-lot").click();

    row(page, "lot-row", 0).getByTestId("lotArrivedOn").fill("2026-12-18");

    assertThat(row(page, "lot-row", 0).getByTestId("usable-until")).hasText("2026/12/23（水）");
    row(page, "lot-row", 0).getByTestId("lotArrivedOn").fill("2026-12-10");
    row(page, "lot-row", 0).getByTestId("lotQuantity").fill("5");
    page.getByTestId("save").click();
    assertThat(page.getByTestId("alert")).hasText("1 か所を直してください。");
    assertThat(page.getByTestId("lotArrivedOn-error")).hasText("使える最後の日（2026/12/15（火））を過ぎています。");
    assertThat(page.getByTestId("lotArrivedOn")).isFocused();
    assertThat(page.getByTestId("lotArrivedOn")).hasValue("2026-12-10");
  }

  @Test
  void 先に更新されていたら_入力が残り_最新の内容を見ると自分の入力は参考として残る() {
    shop.item("赤バラ");
    Page page = purchaser();
    Page other = purchaser();
    page.navigate("/staff/inventory/1");
    other.navigate("/staff/inventory/1");
    other.getByTestId("countedOn").fill("2026-12-21");
    other.getByTestId("save").click();
    assertThat(other.getByTestId("saved")).isVisible();

    page.getByTestId("countedOn").fill("2026-12-20");
    page.getByTestId("save").click();

    assertThat(page.getByTestId("alert")).containsText("ほかの人が先に更新しました。");
    assertThat(page.getByTestId("conflict")).containsText("さんが先に更新しました。");
    assertThat(page.getByTestId("countedOn")).hasValue("2026-12-20");
    page.getByTestId("latest").click();
    assertThat(page.getByTestId("countedOn")).hasValue("2026-12-21");
    assertThat(page.getByTestId("reference")).containsText("保存されていません");
    assertThat(page.getByTestId("reference")).containsText("2026/12/20");
  }

  @Test
  void 保存していない変更があるまま別の単品を選ぶと_小窓で確かめる() {
    shop.item("赤バラ");
    shop.item("カスミソウ");
    Page page = purchaser();
    page.navigate("/staff/inventory/1");
    // 変更がなければ、小窓は出ない
    page.getByTestId("stock-item")
        .nth(1)
        .getByRole(com.microsoft.playwright.options.AriaRole.LINK)
        .click();
    assertPath(page, "/staff/inventory/2");

    page.getByTestId("countedOn").fill("2026-12-20");
    page.getByTestId("stock-item")
        .first()
        .getByRole(com.microsoft.playwright.options.AriaRole.LINK)
        .click();
    assertThat(page.getByRole(com.microsoft.playwright.options.AriaRole.DIALOG)).isVisible();
    assertThat(page.getByTestId("leave-stay")).isFocused();
    page.getByTestId("leave-stay").click();
    assertPath(page, "/staff/inventory/2");
    assertThat(page.getByTestId("countedOn")).hasValue("2026-12-20");

    page.getByTestId("stock-item")
        .first()
        .getByRole(com.microsoft.playwright.options.AriaRole.LINK)
        .click();
    page.getByTestId("leave-go").click();
    assertPath(page, "/staff/inventory/1");
  }

  @Test
  void JavaScript_を止めても_行を足して保存できる() {
    shop.item("赤バラ");
    Page page = open(DESKTOP_WIDTH, false, testAccounts.loggedInStaff(Role.PURCHASER));
    page.navigate("/staff/inventory/1");
    page.getByTestId("countedOn").fill("2026-12-21");
    page.getByTestId("add-lot").click();
    assertThat(page.getByTestId("lotArrivedOn")).isFocused();
    page.getByTestId("lotArrivedOn").fill("2026-12-18");
    page.getByTestId("lotQuantity").fill("30");
    page.getByTestId("save").last().click();

    assertThat(page.getByTestId("saved")).hasText("保存しました。");
    assertThat(page.getByTestId("usable-until")).hasText("2026/12/23（水）");
  }

  @Test
  void キーボードだけで_在庫を入れて保存できる() {
    shop.item("赤バラ");
    Page page = purchaser();
    page.navigate("/staff/inventory/1");
    Hands keys = new Hands.Keyboard(page);

    keys.enterDate("countedOn", 2026, 12, 21);
    keys.use("add-lot");
    keys.enterDate("lotArrivedOn", 2026, 12, 18);
    keys.enter("lotQuantity", "30");
    keys.use("save");

    assertThat(page.getByTestId("saved")).hasText("保存しました。");
  }

  @Test
  void 新しい画面と状態は_axe_の違反がなく_決めた幅で横にはみ出さない() {
    ScreenInspection screens = new ScreenInspection();
    String name = "花".repeat(100);
    shop.item(name);
    shop.item("カスミソウ");
    jdbc.update("update catalog.item set supplier_name = ?", "W".repeat(100));
    for (int width : new int[] {DESKTOP_WIDTH, 1024}) {
      Page page = open(width, testAccounts.loggedInStaff(Role.PURCHASER));
      page.navigate("/staff/inventory");
      screens.inspect("S-06（選ぶ前 " + width + "）", page);
      page.navigate("/staff/inventory/1");
      screens.inspect("S-06（未入力 " + width + "）", page);
      page.getByTestId("add-lot").click();
      page.getByTestId("add-arrival").click();
      page.getByTestId("lotArrivedOn").fill("2026-12-10");
      page.getByTestId("lotQuantity").fill("5");
      page.getByTestId("save").click();
      screens.inspectError("S-06（誤り " + width + "）", page, page.getByTestId("lotArrivedOn"));
    }
    screens.assertAll();
  }

  private Page purchaser() {
    return open(DESKTOP_WIDTH, testAccounts.loggedInStaff(Role.PURCHASER));
  }

  private static com.microsoft.playwright.Locator row(Page page, String testId, int index) {
    return page.getByTestId(testId).nth(index);
  }
}
