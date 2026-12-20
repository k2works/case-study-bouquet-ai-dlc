package com.bouquet;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.bouquet.shared.Role;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.SelectOption;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** U3 で変えた画面の、すべての状態を検査します。axe の違反が 0 件で、決めた幅で横スクロールが出ないことを確かめます（NFR2.8、NFR3.4）。 */
@Tag("u3")
class ProductAccessibilityTest extends BrowserTest {

  private final ScreenInspection screens = new ScreenInspection();

  @Test
  void 商品がないときの画面() {
    Page staff = staff();
    staff.navigate("/staff/items");
    screens.inspect("S-04（なし）", staff);
    staff.navigate("/staff/bouquets");
    screens.inspect("S-05（なし）", staff);
    staff.navigate("/staff/bouquets/new");
    screens.inspect("S-05b（単品なし）", staff);
    Page visitor = open(PHONE_WIDTH);
    visitor.navigate("/");
    screens.inspect("S-01（なし）", visitor);
    screens.assertAll();
  }

  @ParameterizedTest(name = "100 文字の名前の種類 {index}")
  @ValueSource(strings = {"花", "W", "i"})
  void 長い名前の画面(String letter) {
    String name = letter.repeat(97);
    long bouquetId = shop.bouquet(name, 9_999_999);
    jdbc.update("update catalog.item set name = ?, supplier_name = ?", letter.repeat(100), name);
    Page staff = staff();
    for (String path :
        List.of(
            "/staff/items?saved=1",
            "/staff/items/new",
            "/staff/items/1/edit",
            "/staff/bouquets?registered=1",
            "/staff/bouquets/new",
            "/staff/bouquets/1/edit")) {
      staff.navigate(path);
      screens.inspect(path, staff);
    }
    Page customer = open(PHONE_WIDTH, testAccounts.loggedInCustomer());
    customer.navigate("/");
    screens.inspect("S-01", customer);
    openConfirmation(customer, bouquetId);
    screens.inspect("S-02b", customer);
    jdbc.update("update catalog.bouquet set sale_status = 'STOPPED'");
    customer.getByTestId("place-order").click();
    screens.inspectError("S-02b（販売停止）", customer, customer.getByTestId("alert"));
    screens.assertAll();
  }

  @Test
  void 単品の誤りと知らせのある画面() {
    shop.item("赤バラ");
    Page staff = staff();
    staff.navigate("/staff/items/1/edit");
    staff.getByTestId("shelfLifeDays").fill("0");
    staff.getByTestId("supplierName").fill("");
    staff.getByTestId("save").click();
    screens.inspectError("S-04b", staff, staff.getByTestId("shelfLifeDays"));
    staff.navigate("/staff/items/1/edit");
    jdbc.update("update catalog.item set revision = revision + 1");
    staff.getByTestId("save").click();
    screens.inspectError("S-04b（先に更新）", staff, staff.getByTestId("alert"));
    screens.assertAll();
  }

  @Test
  void 花束の誤りと知らせのある画面() {
    shop.bouquet("春の花束", 3000);
    Page staff = staff();
    staff.navigate("/staff/bouquets/1/edit");
    staff.getByTestId("add-row").click();
    staff.getByTestId("item").last().selectOption(new SelectOption().setLabel("春の花束の花材"));
    staff.getByTestId("add-row").click();
    staff.getByTestId("save").click();
    screens.inspectError("S-05b（行の誤り）", staff, staff.getByLabel("2 行目の単品"));

    staff.navigate("/staff/bouquets/1/edit");
    staff.getByTestId("remove-row").click();
    staff.getByTestId("save").click();
    screens.inspectError("S-05b（行なし）", staff, staff.getByLabel("1 行目の単品"));
    assertThat(staff.getByTestId("composition-error")).hasText("単品を 1 つ以上選んでください。");

    staff.navigate("/staff/bouquets/1/edit");
    jdbc.update("update catalog.bouquet set revision = revision + 1");
    staff.getByTestId("save").click();
    screens.inspectError("S-05b（先に更新）", staff, staff.getByTestId("alert"));

    staff.navigate("/staff/bouquets");
    staff.getByTestId("change-sale-status").click();
    assertThat(staff.getByTestId("stopped")).isFocused();
    screens.inspect("S-05（販売停止）", staff);
    staff.locator("[name=saleStatus]").evaluate("field => field.value = 'SOLD'");
    staff.getByTestId("change-sale-status").click();
    screens.inspectError("S-05（切り替えの誤り）", staff, staff.getByTestId("alert"));
    screens.assertAll();
  }

  private Page staff() {
    return open(DESKTOP_WIDTH, testAccounts.loggedInStaff(Role.PURCHASER, Role.FLORIST));
  }

  private static void openConfirmation(Page page, long bouquetId) {
    page.navigate("/orders/new?bouquetId=" + bouquetId);
    fillOrder(page);
    page.getByTestId("to-confirm").click();
    assertThat(page.getByTestId("place-order")).isVisible();
  }
}
