package com.bouquet;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import com.bouquet.testing.TestClock;
import com.microsoft.playwright.Page;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** U2 で増えた画面の状態を検査します。axe の違反が 0 件で、横スクロールが出ないことを確かめます（NFR2.4、NFR3.3）。 */
@Tag("u2")
class AccountScreensAccessibilityTest extends BrowserTest {

  private final ScreenInspection screens = new ScreenInspection();

  @Test
  void ログインと会員登録の_増えた状態() {
    testAccounts.customer("例 太郎", "taro@example.com");
    Page visitor = open(PHONE_WIDTH);
    visitor.navigate("/login?notice=expired");
    assertThat(visitor.getByTestId("notice")).isVisible();
    screens.inspect("S-08（期限切れの知らせ）", visitor);
    fail(visitor);
    screens.inspectError("S-08（停止）", visitor, visitor.getByTestId("alert"));

    visitor.navigate("/register");
    visitor.getByTestId("name").fill("例 次郎");
    visitor.getByTestId("email").fill("taro@example.com");
    visitor.getByTestId("phone").fill("000-0000-0003");
    visitor.getByTestId("password").fill("rei-no-aikotoba");
    visitor.getByTestId("register").click();
    screens.inspectError("S-09（登録済み）", visitor, visitor.getByTestId("email"));

    Page staff = open(DESKTOP_WIDTH);
    staff.navigate("/staff/login?notice=logged-out");
    screens.inspect("S-10（ログアウトの知らせ）", staff);
    fail(staff);
    screens.inspectError("S-10（停止）", staff, staff.getByTestId("alert"));
    screens.assertAll();
  }

  @Test
  void 期限の知らせが出ている画面と_使えない画面() {
    shop.bouquet("記念日のバラ", 5000);
    showWarning(
        "S-02a（期限の知らせ）", PHONE_WIDTH, testAccounts.loggedInCustomer(), "/orders/new?bouquetId=1");
    showWarning(
        "S-04b（期限の知らせ）",
        DESKTOP_WIDTH,
        testAccounts.loggedInStaff(Role.PURCHASER),
        "/staff/items/new");

    Page florist = open(DESKTOP_WIDTH, testAccounts.loggedInStaff(Role.FLORIST));
    florist.navigate("/staff/orders");
    assertThat(florist.getByTestId("back")).isVisible();
    screens.inspect("S-13", florist);
    screens.assertAll();
  }

  private void showWarning(String screen, int width, SessionToken token, String path) {
    testClock.set(TestClock.DEFAULT_NOW);
    Page page = open(width, token);
    page.clock().install();
    page.navigate(path);
    testClock.set(TestClock.DEFAULT_NOW.plusMinutes(116));
    page.clock().runFor("01:56:00");
    assertThat(page.getByTestId("session-warning")).isVisible();
    screens.inspect(screen, page);
    testClock.set(TestClock.DEFAULT_NOW);
  }

  private static void fail(Page page) {
    for (int i = 1; i <= 5; i++) {
      page.getByTestId("email").fill("hanako@example.com");
      page.getByTestId("password").fill("chigau-aikotoba");
      page.getByTestId("login").click();
      assertThat(page.getByTestId("password")).hasValue("");
    }
    assertThat(page.getByTestId("alert")).containsText("ログインを止めています");
  }
}
