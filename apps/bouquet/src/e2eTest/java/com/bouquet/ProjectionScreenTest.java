package com.bouquet;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.bouquet.projection.ProjectionScenes;
import com.bouquet.shared.Role;
import com.microsoft.playwright.Page;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * 在庫推移（S-07）を、画面から通します（AC4.4.1〜AC4.4.6、AC4.5.1〜AC4.5.3、AC4.6.1〜AC4.6.3、AC4.7.1、AC4.7.2、NFR2.22〜NFR2.25、NFR3.7）。
 *
 * <p>今日は 2026/12/21 です。赤バラは、12/19 に入荷した 30 本（使える最後の日は 12/24）を 12/21 に数え、12/22 に 20 本入荷します。
 */
@Tag("u6")
class ProjectionScreenTest extends BrowserTest {

  private final ScreenInspection screens = new ScreenInspection();

  @BeforeEach
  void 赤バラとかすみ草を用意する() {
    long rose = shop.item("赤バラ");
    shop.item("かすみ草");
    ProjectionScenes.stock(jdbc, rose, "2026-12-21");
    ProjectionScenes.lot(jdbc, rose, "2026-12-19", 30);
    ProjectionScenes.arrival(jdbc, rose, "2026-12-22", 20);
    ProjectionScenes.order(jdbc, rose, "2026-12-21", 10, false);
    ProjectionScenes.order(jdbc, rose, "2026-12-22", 5, false);
    ProjectionScenes.order(jdbc, rose, "2026-12-25", 30, false);
  }

  private Page staff(Role... roles) {
    return open(DESKTOP_WIDTH, testAccounts.loggedInStaff(roles));
  }

  @Test
  void 開くと先頭の単品の_14_日分の表と条件が出て_不足と廃棄は色と文章の両方で示される() {
    Page page = staff(Role.PURCHASER);
    page.navigate("/staff/projection");

    assertThat(page.getByTestId("item-name")).hasText("赤バラ");
    assertThat(page.getByTestId("purchase-unit")).hasText("10 本");
    assertThat(page.getByTestId("lead-time")).hasText("2 日");
    assertThat(page.getByTestId("arrives-on")).hasText("12/23（水）");
    assertThat(page.getByTestId("counted-on")).hasText("12/21（月）");
    assertThat(page.getByTestId("day-row")).hasCount(14);
    assertThat(page.getByTestId("day-row").nth(0)).containsText("12/21（月）");
    assertThat(page.getByTestId("balance").nth(0)).hasText("20");
    assertThat(page.getByTestId("balance").nth(1)).hasText("35");
    assertThat(page.getByTestId("waste-day")).hasText("12/24（木）（15 本）");
    assertThat(page.getByTestId("day-row").nth(3).getByTestId("waste-text")).hasText("廃棄：15 本");
    assertThat(page.getByTestId("day-row").nth(3)).hasClass(Pattern.compile("waste"));
    assertThat(page.getByTestId("day-row").nth(4).getByTestId("shortage-text"))
        .hasText("不足：10 本足りません");
    assertThat(page.getByTestId("day-row").nth(4)).hasClass(Pattern.compile("short"));
    assertThat(page.getByTestId("balance").nth(4)).hasText("−10");
    assertThat(page.getByTestId("shortage-day").first()).hasText("12/25（金）（10 本）");
    assertThat(page.getByTestId("beyond")).hasText("15 日目以降の不足は、この画面では分かりません。");
    // 色は行の背景に付き、色を消しても、同じ行の文章で読める
    assertThat(page.getByTestId("day-row").nth(4)).hasCSS("background-color", "rgb(253, 236, 234)");
    assertThat(page.getByTestId("day-row").nth(3)).hasCSS("background-color", "rgb(255, 243, 209)");
    assertThat(page.getByTestId("day-row").nth(0)).not().hasClass(Pattern.compile("short|waste"));
    assertThat(page.getByTestId("enter-stock")).hasText("在庫と入荷予定を直す");
    assertThat(page.getByText("発注する")).hasCount(0);
  }

  @Test
  void 単品を選ぶだけで切り替わり_数えていない単品には案内が出る() {
    Page page = staff(Role.PURCHASER);
    page.navigate("/staff/projection");

    page.getByTestId("item-select").selectOption("2");

    assertThat(page).hasURL(Pattern.compile(".*/staff/projection\\?itemId=2"));
    assertThat(page.getByTestId("item-name")).hasText("かすみ草");
    assertThat(page.getByTestId("not-counted")).hasText("かすみ草 の在庫がまだ入っていないため、在庫推移を計算できません。");
    assertThat(page.getByTestId("day-row")).hasCount(0);
    assertThat(page.getByTestId("purchase-unit")).hasText("10 本");
    assertThat(page.getByTestId("enter-stock")).hasText("在庫を入力する");
    assertThat(page.getByTestId("item-select")).hasValue("2");
  }

  @Test
  void スクリプトが止まっていても_表示するボタンで切り替えられる() {
    Page page = open(DESKTOP_WIDTH, false, testAccounts.loggedInStaff(Role.PURCHASER));
    page.navigate("/staff/projection");

    page.getByTestId("item-select").selectOption("2");
    assertThat(page.getByTestId("item-name")).hasText("赤バラ");
    page.getByTestId("show").click();

    assertThat(page.getByTestId("item-name")).hasText("かすみ草");
  }

  @Test
  void キーボードだけで_単品を選び_表示できる() {
    Page page = open(DESKTOP_WIDTH, false, testAccounts.loggedInStaff(Role.PURCHASER));
    page.navigate("/staff/projection");

    page.getByTestId("item-select").focus();
    assertThat(page.getByTestId("item-select")).isFocused();
    page.getByTestId("item-select").selectOption("2");
    page.keyboard().press("Tab");
    assertThat(page.getByTestId("show")).isFocused();
    page.keyboard().press("Enter");

    assertThat(page.getByTestId("item-name")).hasText("かすみ草");
  }

  @Test
  void 受注スタッフには同じ表が出て_仕入スタッフに頼む案内が出る() {
    Page page = staff(Role.ORDER_CLERK);
    page.navigate("/staff/projection");

    assertThat(page.getByTestId("day-row")).hasCount(14);
    assertThat(page.getByTestId("enter-stock")).hasCount(0);
    assertThat(page.locator("nav a")).hasText(new String[] {"受注", "在庫推移"});
    page.getByTestId("item-select").selectOption("2");
    assertThat(page.getByTestId("ask-purchaser")).hasText("仕入スタッフに入力を頼んでください。");
  }

  @Test
  void 数えた日が今日でないときは_その日の在庫に基づくと出る() {
    jdbc.update("update inventory.item_stock set counted_on = date '2026-12-20'");

    Page page = staff(Role.PURCHASER);
    page.navigate("/staff/projection?itemId=1");

    assertThat(page.getByTestId("earlier-count"))
        .hasText("12/20（日） に数えた在庫をもとに計算しています。今日の在庫を入れると、より正しくなります。");
    assertThat(page.getByTestId("counted-on")).hasText("12/20（日）");
    assertThat(page.getByTestId("day-row")).hasCount(14);
  }

  @Test
  void 単品がないときは_単品がありませんと出る() {
    jdbc.update("truncate inventory.item_stock, catalog.item restart identity cascade");

    Page page = staff(Role.PURCHASER);
    page.navigate("/staff/projection");

    assertThat(page.getByTestId("no-items")).hasText("単品がありません。");
    assertThat(page.getByTestId("day-row")).hasCount(0);
  }

  @Test
  void 在庫を入力するボタンで_在庫と入荷予定の画面へ移る() {
    Page page = staff(Role.PURCHASER);
    page.navigate("/staff/projection");

    page.getByTestId("enter-stock").click();

    assertPath(page, "/staff/inventory/1");
  }

  @Test
  void 役割のない人が開くと_使えない画面になる() {
    Page page = staff(Role.FLORIST);
    page.navigate("/staff/projection");

    assertThat(page.locator("h1")).hasText("この画面は使えません");
    assertThat(page.getByTestId("day-row")).hasCount(0);
  }

  @Test
  void すべての状態で_axe_の違反がなく_決めた幅で横にはみ出さない() {
    jdbc.update("update catalog.item set name = ? where item_id = 2", "花".repeat(100));
    for (int width : new int[] {DESKTOP_WIDTH, 1024}) {
      Page purchaser = open(width, testAccounts.loggedInStaff(Role.PURCHASER));
      purchaser.navigate("/staff/projection");
      screens.inspect("S-07（通常 " + width + "）", purchaser);
      purchaser.navigate("/staff/projection?itemId=2");
      screens.inspect("S-07（数えていない 仕入 " + width + "）", purchaser);
      Page clerk = open(width, testAccounts.loggedInStaff(Role.ORDER_CLERK));
      clerk.navigate("/staff/projection?itemId=2");
      screens.inspect("S-07（数えていない 受注 " + width + "）", clerk);
    }
    jdbc.update("update inventory.item_stock set counted_on = date '2026-12-20'");
    Page stale = staff(Role.PURCHASER);
    stale.navigate("/staff/projection?itemId=1");
    screens.inspect("S-07（数えた日が今日でない）", stale);
    jdbc.update("delete from ordering.customer_order_component");
    jdbc.update("delete from ordering.customer_order");
    stale.navigate("/staff/projection?itemId=1");
    screens.inspect("S-07（不足も廃棄もなし）", stale);
    jdbc.update("truncate inventory.item_stock, catalog.item restart identity cascade");
    stale.navigate("/staff/projection");
    screens.inspect("S-07（単品がない）", stale);
    screens.assertAll();
  }
}
