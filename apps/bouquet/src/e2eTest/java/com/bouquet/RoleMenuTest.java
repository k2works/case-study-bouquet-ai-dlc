package com.bouquet;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.bouquet.accounts.screen.Credentials;
import com.bouquet.shared.Role;
import com.microsoft.playwright.Page;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** 役割ごとのメニューと、使えない画面（S-13）を、画面から通します（AC5.2.1、AC5.2.4、BR12.1〜BR12.4）。 */
@Tag("u2")
class RoleMenuTest extends BrowserTest {

  @ParameterizedTest
  @CsvSource({
    "ORDER_CLERK, 受注|在庫推移, /staff/orders",
    "PURCHASER, 単品|在庫と入荷予定|在庫推移, /staff/items",
    "FLORIST, 花束, /staff/bouquets"
  })
  void ログインすると_自分の役割で使える画面だけがメニューに並ぶ(Role role, String titles, String first) {
    Credentials staff = testAccounts.staff("staff@example.com", role);
    Page page = open(DESKTOP_WIDTH);
    page.navigate("/staff/login");
    page.getByTestId("email").fill(staff.email());
    page.getByTestId("password").fill(staff.password());
    page.getByTestId("login").click();

    assertPath(page, first);
    assertThat(page.locator("nav a")).hasText(titles.split("\\|"));
  }

  @Test
  void 使えない画面から_戻るボタンで使える最初の画面へ戻る() {
    shop.item("赤バラ");
    Page page = open(DESKTOP_WIDTH, testAccounts.loggedInStaff(Role.FLORIST));
    page.navigate("/staff/items");

    assertThat(page.locator("h1")).hasText("この画面は使えません");
    assertThat(main(page)).not().containsText("赤バラ");
    assertThat(page.getByTestId("back")).hasText("花束へ戻る");
    page.getByTestId("back").click();

    assertPath(page, "/staff/bouquets");
    assertThat(page.locator("h1")).hasText("花束");
  }

  /** AC5.2.3 の、単品と花束の 3 行です。 */
  @ParameterizedTest
  @CsvSource({
    "FLORIST, /staff/items, /staff/bouquets",
    "PURCHASER, /staff/bouquets, /staff/items",
    "ORDER_CLERK, /staff/bouquets, /staff/orders"
  })
  @Tag("u3")
  void 役割にない商品の画面は使えず_自分の画面は使える(Role role, String refused, String allowed) {
    shop.bouquet("春の花束", 3000);
    Page page = open(DESKTOP_WIDTH, testAccounts.loggedInStaff(role));

    for (String path : new String[] {refused, refused + "/new", refused + "/1/edit"}) {
      page.navigate(path);
      assertThat(page.locator("h1")).hasText("この画面は使えません");
      assertThat(main(page)).not().containsText("春の花束");
    }
    page.navigate(allowed);
    assertThat(page.locator("h1")).not().hasText("この画面は使えません");
  }

  @Test
  void 開いている間に役割が変わると_次の操作で使えない画面になる() {
    Page page = open(DESKTOP_WIDTH, testAccounts.loggedInStaff(Role.PURCHASER));
    page.navigate("/staff/items/new");
    jdbc.update("update accounts.staff_role set role = 'ORDER_CLERK'");
    for (String field :
        new String[] {"name", "shelfLifeDays", "purchaseUnit", "leadTimeDays", "supplierName"}) {
      page.getByTestId(field).fill("5");
    }

    page.getByTestId("save").click();

    assertThat(page.locator("h1")).hasText("この画面は使えません");
    assertThat(page.locator("nav a")).hasText(new String[] {"受注", "在庫推移"});
    org.assertj.core.api.Assertions.assertThat(countOf("catalog.item")).isZero();
  }

  @Test
  void 得意先がスタッフ向けの画面を開くと_スタッフのログインへ移り_得意先のログインは残る() {
    Page page = open(DESKTOP_WIDTH, testAccounts.loggedInCustomer());
    page.navigate("/staff/items");

    assertPath(page, "/staff/login?return=%2Fstaff%2Fitems");
    assertThat(page.locator("nav")).hasCount(0);
    page.navigate("/");
    assertThat(page.getByTestId("customer-name")).hasText("例 太郎 さん");
  }
}
