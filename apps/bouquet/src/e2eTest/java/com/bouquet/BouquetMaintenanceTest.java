package com.bouquet;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.bouquet.shared.Role;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.SelectOption;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * 花束の登録と修正、販売の停止と再開（S-05、S-05b）を、画面から通します。
 *
 * <p>AC1.3.2〜AC1.3.4、AC1.4.1〜AC1.4.5、AC2.1.1、AC2.1.3、BR14.6、BR15.2、BR15.3、BR16.1、NFR2.9、NFR2.11
 * を確かめます。
 */
@Tag("u3")
class BouquetMaintenanceTest extends BrowserTest {

  @Test
  void 行を外した後も_誤りは元の欄と結び付いたまま残る() {
    shop.item("R 赤バラ");
    shop.item("K カスミソウ");
    Page page = florist();
    page.navigate("/staff/bouquets/new");
    page.getByTestId("name").fill("記念日のバラ");
    page.getByTestId("price").fill("5000");
    fillRow(page, 0, "R 赤バラ", "10");
    page.getByTestId("add-row").click();
    page.getByTestId("quantity").nth(1).fill("5");
    page.getByTestId("add-row").click();
    fillRow(page, 2, "K カスミソウ", "0");

    page.getByTestId("save").click();

    assertThat(page.getByTestId("alert")).hasText("2 か所を直してください。");
    assertThat(page.getByLabel("2 行目の単品")).isFocused();
    assertThat(page.getByLabel("2 行目の単品")).hasAccessibleDescription("単品を選んでください。");
    assertThat(page.getByLabel("2 行目の数量")).hasAccessibleDescription("");
    page.getByLabel("2 行目を外す").click();
    Locator quantity = page.getByLabel("2 行目の数量");
    assertThat(quantity).hasValue("0");
    assertThat(quantity).hasAccessibleDescription("1 以上の整数を入力してください。");

    // 足した行には、誤りが付かない
    page.getByTestId("add-row").click();
    assertThat(page.getByLabel("3 行目の数量")).hasAccessibleDescription("");
    page.getByLabel("3 行目を外す").click();
    quantity.fill("3");
    page.getByTestId("save").click();
    assertPath(page, "/staff/bouquets?registered=1");
    assertThat(page.getByTestId("registered")).hasText("記念日のバラを登録しました。");
    assertThat(cells(page))
        .hasText(new String[] {"記念日のバラ", "5,000 円", "R 赤バラ 10、K カスミソウ 3", "販売中", "直す 販売を止める"});
  }

  @Test
  void 同じ単品の行は_表の上で知らせ_同じ名前の花束は断る() {
    shop.bouquet("春の花束", 3000);
    shop.item("R 赤バラ");
    Page page = florist();
    page.navigate("/staff/bouquets/new");
    page.getByTestId("name").fill("春の花束");
    page.getByTestId("price").fill("0");
    fillRow(page, 0, "R 赤バラ", "1");
    page.getByTestId("add-row").click();
    fillRow(page, 1, "R 赤バラ", "2");

    page.getByTestId("save").click();

    assertThat(page.getByTestId("name")).isFocused();
    assertThat(page.getByTestId("name-error")).hasText("同じ名前の花束が、すでに登録されています。");
    assertThat(page.getByTestId("price-error")).hasText("1 以上の整数を入力してください。");
    String repeated = "R 赤バラが 2 行あります。1 行にまとめてください。";
    assertThat(page.getByTestId("composition-error")).hasText(repeated);
    assertThat(page.getByLabel("2 行目の単品")).hasAccessibleDescription(repeated);
  }

  @Test
  void キーボードだけで_登録と修正と切り替えができる() {
    shop.item("R 赤バラ");
    Page page = florist();
    Hands hands = new Hands.Keyboard(page);
    page.navigate("/staff/bouquets");
    hands.use("new-bouquet");
    hands.enter("name", "記念日のバラ");
    hands.enter("price", "5000");
    hands.choose("item", "R 赤バラ");
    hands.enter("quantity", "10");
    hands.use("save");
    assertThat(page.getByTestId("registered")).isFocused();

    hands.use("edit");
    hands.enter("price", "6000");
    hands.use("save");
    assertThat(page.getByTestId("saved")).hasText("記念日のバラを保存しました。");
    assertThat(cells(page).nth(1)).hasText("6,000 円");

    hands.use("change-sale-status");
    assertThat(page.getByTestId("stopped")).hasText("記念日のバラの販売を止めました。");
    assertThat(page.getByTestId("sale-status")).hasText("販売停止");
    hands.use("change-sale-status");
    assertThat(page.getByTestId("resumed")).hasText("記念日のバラを販売中に戻しました。");
    assertThat(page.getByTestId("sale-status")).hasText("販売中");
  }

  @ParameterizedTest(name = "マウスで使う：{0}")
  @ValueSource(booleans = {true, false})
  void 単品の欄を使うと_一覧がそろい_選んだ単品は変わらない(boolean mouse) {
    shop.bouquet("春の花束", 3000);
    shop.item("R 赤バラ");
    Page page = florist();
    page.navigate("/staff/bouquets/1/edit");
    Locator item = page.getByTestId("item");
    assertThat(item.locator("option")).hasCount(2);
    assertThat(page.getByTestId("show-items")).hasCount(0);

    if (mouse) {
      item.dispatchEvent("pointerdown");
    } else {
      item.focus();
    }

    assertThat(item.locator("option")).hasText(new String[] {"選んでください", "R 赤バラ", "春の花束の花材"});
    assertThat(item.locator("option:checked")).hasText("春の花束の花材");
    item.selectOption(new SelectOption().setLabel("R 赤バラ"));
    page.getByTestId("quantity").click();
    item.focus();
    assertThat(item.locator("option:checked")).hasText("R 赤バラ");
    page.getByTestId("save").click();
    assertThat(cells(page).nth(2)).containsText("R 赤バラ");
  }

  @Test
  void 単品を選び直した後に_ブラウザーで戻ると_単品も数量も保存した内容になる() {
    shop.bouquet("春の花束", 3000);
    shop.item("R 赤バラ");
    Page page = florist();
    page.navigate("/staff/bouquets/1/edit");
    fillRow(page, 0, "R 赤バラ", "4");
    page.navigate("/staff/bouquets");

    page.goBack();

    assertThat(page.getByTestId("item").locator("option:checked")).hasText("春の花束の花材");
    assertThat(page.getByTestId("quantity")).hasValue("10");
  }

  @Test
  void JavaScript_を止めても_行を変えて修正できる() {
    shop.bouquet("春の花束", 3000);
    shop.item("R 赤バラ");
    Page page = open(DESKTOP_WIDTH, false, testAccounts.loggedInStaff(Role.FLORIST));
    page.navigate("/staff/bouquets");
    page.getByTestId("edit").click();
    page.getByTestId("name").fill("夏の花束");
    assertThat(page.getByTestId("item").locator("option")).hasCount(2);
    page.getByTestId("show-items").click();
    assertThat(page.getByTestId("item").locator("option")).hasCount(3);
    assertThat(page.getByTestId("name")).hasValue("夏の花束");
    page.getByTestId("add-row").click();

    assertThat(page.locator("h1")).hasText("花束を直す");
    assertThat(page.getByLabel("2 行目の単品")).isFocused();
    fillRow(page, 1, "R 赤バラ", "4");
    page.getByLabel("1 行目を外す").click();
    assertThat(page.getByTestId("row")).hasCount(1);
    page.getByTestId("save").last().click();

    assertThat(page.getByTestId("saved")).hasText("夏の花束を保存しました。");
    assertThat(cells(page).nth(2)).hasText("R 赤バラ 4");
  }

  @Test
  void 販売を止めると得意先から見えなくなり_戻すとまた見え_受注は変わらない() {
    long bouquetId = shop.bouquet("春の花束", 3000);
    Page customer = open(PHONE_WIDTH, testAccounts.loggedInCustomer());
    confirmOrder(customer, bouquetId);
    customer.getByTestId("place-order").click();
    assertPath(customer, "/orders/00001");
    Page page = florist();
    page.navigate("/staff/bouquets");

    page.getByLabel("春の花束の販売を止める").click();

    assertThat(page.getByTestId("bouquet")).hasCount(1);
    assertThat(page.getByTestId("sale-status")).hasText("販売停止");
    assertThat(main(page)).not().containsText("削除");
    customer.navigate("/");
    assertThat(customer.getByTestId("bouquet")).hasCount(0);
    assertThat(customer.getByTestId("no-bouquets")).hasText("現在、注文できる花束がありません。");
    customer.navigate("/orders/00001");
    assertThat(main(customer)).containsText("春の花束");
    assertThat(main(customer)).containsText("3,000 円（税込み）");

    page.getByLabel("春の花束を販売中に戻す").click();

    assertThat(page.getByTestId("sale-status")).hasText("販売中");
    customer.navigate("/");
    assertThat(customer.getByTestId("bouquet")).containsText("春の花束");
  }

  @Test
  void 確認の画面の後に販売を止めたら_確定を断り_選び直すことを示す() {
    long bouquetId = shop.bouquet("春の花束", 3000);
    Page customer = open(PHONE_WIDTH, testAccounts.loggedInCustomer());
    confirmOrder(customer, bouquetId);
    Page page = florist();
    page.navigate("/staff/bouquets/" + bouquetId + "/edit");
    page.getByTestId("saleStatus").selectOption("STOPPED");
    page.getByTestId("save").click();
    assertThat(page.getByTestId("sale-status")).hasText("販売停止");

    customer.getByTestId("place-order").click();

    assertThat(customer.getByTestId("alert")).hasText("この花束は、販売を停止しました。");
    assertThat(customer.getByTestId("alert")).isFocused();
    assertThat(customer.getByTestId("place-order")).hasCount(0);
    assertThat(main(customer)).containsText("東京都例区例町 1-2-3");
    customer.getByTestId("choose-again").click();
    assertPath(customer, "/");
    org.assertj.core.api.Assertions.assertThat(countOf("ordering.customer_order")).isZero();
  }

  @Test
  void ほかの人が先に更新したら_入力を残して知らせ_最新の内容を開ける() {
    shop.bouquet("春の花束", 3000);
    Page first = florist();
    first.navigate("/staff/bouquets/1/edit");
    Page second = first.context().newPage();
    second.navigate("/staff/bouquets");
    second.getByTestId("change-sale-status").click();
    assertThat(second.getByTestId("stopped")).isVisible();

    first.getByTestId("price").fill("4000");
    first.getByTestId("save").click();

    assertThat(first.getByTestId("alert")).containsText("ほかの人が先に更新しました。");
    assertThat(first.getByTestId("price")).hasValue("4000");
    first.getByTestId("latest").click();
    assertThat(first.getByTestId("price")).hasValue("3000");
    assertThat(first.getByTestId("saleStatus")).hasValue("STOPPED");
  }

  private Page florist() {
    return open(DESKTOP_WIDTH, testAccounts.loggedInStaff(Role.FLORIST));
  }

  private static Locator cells(Page page) {
    return page.getByTestId("bouquet").locator("td");
  }

  private static void fillRow(Page page, int row, String item, String quantity) {
    page.getByTestId("item").nth(row).focus();
    page.getByTestId("item").nth(row).selectOption(new SelectOption().setLabel(item));
    page.getByTestId("quantity").nth(row).fill(quantity);
  }

  private static void confirmOrder(Page page, long bouquetId) {
    page.navigate("/orders/new?bouquetId=" + bouquetId);
    fillOrder(page);
    page.getByTestId("to-confirm").click();
    assertThat(page.getByTestId("place-order")).isVisible();
  }
}
