package com.bouquet;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * 11 枚の画面を、ふつうの表示と誤りの表示で検査します（NFR2.1、NFR2.3、NFR3.1、NFR3.2）。
 *
 * <p>axe の違反が 0 件で、決めた幅で横スクロールが出ないことを確かめます。
 */
@Tag("u1")
class AccessibilityTest extends BrowserTest {

  private final ScreenInspection screens = new ScreenInspection();
  private long bouquetId;

  @BeforeEach
  void 花束を用意する() {
    bouquetId = shop.bouquet("記念日のバラ", 5000);
  }

  @Test
  void 得意先向けの_6_枚の画面() {
    Page visitor = open(PHONE_WIDTH);
    visitor.navigate("/");
    screens.inspect("S-01", visitor);
    visitor.navigate("/login?return=%2Forders%2Fnew%3FbouquetId%3D" + bouquetId);
    screens.inspect("S-08", visitor);
    visitor.getByTestId("login").click();
    screens.inspectError("S-08", visitor, visitor.getByTestId("email"));
    visitor.navigate("/register");
    screens.inspect("S-09", visitor);
    visitor.getByTestId("register").click();
    screens.inspectError("S-09", visitor, visitor.getByTestId("name"));

    Page customer = open(PHONE_WIDTH, testAccounts.loggedInCustomer());
    customer.navigate("/orders/new?bouquetId=" + bouquetId);
    screens.inspect("S-02a", customer);
    customer.getByTestId("to-confirm").click();
    // 欄ごとの理由があるときは、最初の誤りの欄へ位置を移す
    screens.inspectError("S-02a", customer, customer.getByTestId("deliveryDate"));
    fillOrder(customer);
    customer.getByTestId("to-confirm").click();
    screens.inspect("S-02b", customer);
    customer.getByTestId("place-order").click();
    screens.inspect("S-02c", customer);
    screens.assertAll();
  }

  @Test
  void スタッフ向けの_5_枚の画面() {
    placeOrder();
    Page visitor = open(DESKTOP_WIDTH);
    visitor.navigate("/staff/login");
    screens.inspect("S-10", visitor);
    visitor.getByTestId("login").click();
    screens.inspectError("S-10", visitor, visitor.getByTestId("email"));

    Page staff = open(DESKTOP_WIDTH, testAccounts.loggedInStaff(Role.values()));
    staff.navigate("/staff/orders");
    screens.inspect("S-03", staff);
    staff.navigate("/staff/items?registered=1");
    screens.inspect("S-04", staff);
    staff.navigate("/staff/items/new");
    screens.inspect("S-04b", staff);
    staff.getByTestId("save").click();
    screens.inspectError("S-04b", staff, staff.getByTestId("name"));
    staff.navigate("/staff/bouquets?registered=" + bouquetId);
    screens.inspect("S-05", staff);
    staff.navigate("/staff/bouquets/new");
    screens.inspect("S-05b", staff);
    staff.getByTestId("save").click();
    screens.inspectError("S-05b", staff, staff.getByTestId("name"));
    screens.assertAll();
  }

  @Test
  void 失敗の画面と_見つからない画面と_使えない画面() {
    Page visitor = open(PHONE_WIDTH);
    visitor.navigate("/unknown");
    screens.inspect("見つからない画面", visitor);
    visitor.navigate("/error");
    screens.inspect("失敗の画面", visitor);
    Page florist = open(DESKTOP_WIDTH, testAccounts.loggedInStaff(Role.FLORIST));
    florist.navigate("/staff/orders");
    screens.inspect("使えない画面", florist);
    screens.assertAll();
  }

  @Test
  void 最初の_Tab_で_本文へ移動できる() {
    for (String path : List.of("/", "/staff/items")) {
      Page page = open(DESKTOP_WIDTH, testAccounts.loggedInStaff(Role.PURCHASER));
      page.navigate(path);
      page.keyboard().press("Tab");
      Locator skip = page.getByTestId("skip");
      assertThat(skip).isFocused();
      assertThat(skip).isInViewport();
      page.keyboard().press("Enter");
      assertThat(main(page)).isFocused();
    }
  }

  private void placeOrder() {
    SessionToken token = testAccounts.loggedInCustomer();
    Page page = open(PHONE_WIDTH, token);
    page.navigate("/orders/new?bouquetId=" + bouquetId);
    fillOrder(page);
    page.getByTestId("to-confirm").click();
    page.getByTestId("place-order").click();
    assertPath(page, "/orders/00001");
  }
}
