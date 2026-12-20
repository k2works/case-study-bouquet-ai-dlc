package com.bouquet;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.bouquet.shared.Role;
import com.microsoft.playwright.Page;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** 単品の登録と修正（S-04、S-04b）を、画面から通します（AC1.1.2〜AC1.1.5、AC1.2.3、BR13.5、BR16.1）。 */
@Tag("u3")
class ItemMaintenanceTest extends BrowserTest {

  private static final String[] BOXES = {
    "name", "shelfLifeDays", "purchaseUnit", "leadTimeDays", "supplierName"
  };

  @Test
  void 誤りは欄の下に出て_最初の誤りの欄へ移り_直すと登録できる() {
    Page page = purchaser();
    page.navigate("/staff/items/new");
    fill(page, "", "0", "1.5", "-1", "A 生花");

    page.getByTestId("save").click();

    assertThat(page.getByTestId("alert")).hasText("4 か所を直してください。");
    assertThat(page.getByTestId("name")).isFocused();
    assertThat(page.getByTestId("name-error")).hasText("単品名を入力してください。");
    assertThat(page.getByTestId("shelfLifeDays-error")).hasText("1 以上の整数を入力してください。");
    assertThat(page.getByTestId("purchaseUnit-error")).hasText("1 以上の整数を入力してください。");
    assertThat(page.getByTestId("leadTimeDays-error")).hasText("0 以上の整数を入力してください。");
    assertThat(page.getByTestId("supplierName-error")).hasCount(0);

    // リードタイムは 0 日でも登録できる
    fill(page, "カスミソウ", "7", "20", "0", "B 園芸");
    page.getByTestId("save").click();

    assertPath(page, "/staff/items?registered=1");
    assertThat(page.getByTestId("registered")).hasText("カスミソウを登録しました。");
    assertThat(page.getByTestId("registered")).isFocused();
    assertThat(page.getByTestId("item").locator("td"))
        .hasText(new String[] {"カスミソウ", "7 日", "20 本", "0 日", "B 園芸", "直す"});
  }

  @Test
  void 同じ名前の単品は_前後の空白が違っても登録できず_入力が残る() {
    shop.item("赤バラ");
    Page page = purchaser();
    page.navigate("/staff/items/new");
    fill(page, "　赤バラ ", "9", "30", "4", "C 花卉");

    page.getByTestId("save").click();

    assertThat(page.getByTestId("name-error")).hasText("同じ名前の単品が、すでに登録されています。");
    assertThat(page.getByTestId("name")).hasValue("　赤バラ ");
    assertThat(page.getByTestId("supplierName")).hasValue("C 花卉");
    page.getByTestId("cancel").click();
    assertThat(page.getByTestId("item")).hasCount(1);
  }

  @Test
  void 一覧から開いて直すと_一覧に反映され_削除の操作はない() {
    shop.item("赤バラ");
    Page page = purchaser();
    page.navigate("/staff/items");
    assertThat(main(page)).not().containsText("削除");
    page.getByLabel("赤バラを直す").click();

    assertThat(page.locator("h1")).hasText("単品を直す");
    assertThat(main(page)).containsText("受付済みの注文の日付は変わりません。");
    assertThat(main(page)).not().containsText("削除");
    assertThat(page.getByTestId("shelfLifeDays")).hasValue("5");
    page.getByTestId("purchaseUnit").fill("");
    page.getByTestId("save").click();
    assertThat(page.getByTestId("purchaseUnit-error")).hasText("購入単位を入力してください。");
    assertThat(page.getByTestId("purchaseUnit")).isFocused();

    page.getByTestId("purchaseUnit").fill("25");
    page.getByTestId("save").click();

    assertThat(page.getByTestId("saved")).hasText("赤バラを保存しました。");
    assertThat(page.getByTestId("item").locator("td"))
        .hasText(new String[] {"赤バラ", "5 日", "25 本", "2 日", "A 生花", "直す"});
  }

  @Test
  void ほかの人が先に更新したら_入力を残して知らせ_最新の内容を開ける() {
    shop.item("赤バラ");
    Page first = purchaser();
    first.navigate("/staff/items/1/edit");
    Page second = first.context().newPage();
    second.navigate("/staff/items/1/edit");
    second.getByTestId("supplierName").fill("先の仕入先");
    second.getByTestId("save").click();
    assertThat(second.getByTestId("saved")).isVisible();

    first.getByTestId("supplierName").fill("後の仕入先");
    first.getByTestId("save").click();

    assertThat(first.getByTestId("alert")).containsText("ほかの人が先に更新しました。");
    assertThat(first.getByTestId("alert")).isFocused();
    assertThat(first.getByTestId("supplierName")).hasValue("後の仕入先");
    first.getByTestId("latest").click();
    assertThat(first.getByTestId("alert")).hasCount(0);
    assertThat(first.getByTestId("supplierName")).hasValue("先の仕入先");
    first.getByTestId("supplierName").fill("後の仕入先");
    first.getByTestId("save").click();
    assertThat(first.getByTestId("saved")).isVisible();
  }

  private Page purchaser() {
    return open(DESKTOP_WIDTH, testAccounts.loggedInStaff(Role.PURCHASER));
  }

  private static void fill(Page page, String... values) {
    for (int i = 0; i < BOXES.length; i++) {
      page.getByTestId(BOXES[i]).fill(values[i]);
    }
  }
}
