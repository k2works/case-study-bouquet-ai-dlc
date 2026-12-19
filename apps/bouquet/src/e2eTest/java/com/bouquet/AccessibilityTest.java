package com.bouquet;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import com.deque.html.axecore.playwright.AxeBuilder;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import java.util.List;
import org.assertj.core.api.SoftAssertions;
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

  private final SoftAssertions softly = new SoftAssertions();
  private long bouquetId;

  @BeforeEach
  void 花束を用意する() {
    bouquetId = shop.bouquet("記念日のバラ", 5000);
  }

  @Test
  void 得意先向けの_6_枚の画面() {
    Page visitor = open(PHONE_WIDTH);
    visitor.navigate("/");
    inspect("S-01", visitor);
    visitor.navigate("/login?return=%2Forders%2Fnew%3FbouquetId%3D" + bouquetId);
    inspect("S-08", visitor);
    visitor.getByTestId("login").click();
    inspectError("S-08", visitor);
    visitor.navigate("/register");
    inspect("S-09", visitor);
    visitor.getByTestId("register").click();
    inspectError("S-09", visitor);

    Page customer = open(PHONE_WIDTH, testAccounts.loggedInCustomer());
    customer.navigate("/orders/new?bouquetId=" + bouquetId);
    inspect("S-02a", customer);
    customer.getByTestId("to-confirm").click();
    inspectError("S-02a", customer);
    fillOrder(customer);
    customer.getByTestId("to-confirm").click();
    inspect("S-02b", customer);
    customer.getByTestId("place-order").click();
    inspect("S-02c", customer);
    softly.assertAll();
  }

  @Test
  void スタッフ向けの_5_枚の画面() {
    placeOrder();
    Page visitor = open(DESKTOP_WIDTH);
    visitor.navigate("/staff/login");
    inspect("S-10", visitor);
    visitor.getByTestId("login").click();
    inspectError("S-10", visitor);

    Page staff = open(DESKTOP_WIDTH, testAccounts.loggedInStaff(Role.values()));
    staff.navigate("/staff/orders");
    inspect("S-03", staff);
    staff.navigate("/staff/items?registered=1");
    inspect("S-04", staff);
    staff.navigate("/staff/items/new");
    inspect("S-04b", staff);
    staff.getByTestId("save").click();
    inspectError("S-04b", staff);
    staff.navigate("/staff/bouquets/new?registered=" + bouquetId);
    inspect("S-05b", staff);
    staff.getByTestId("save").click();
    inspectError("S-05b", staff);
    softly.assertAll();
  }

  @Test
  void 失敗の画面と_見つからない画面と_使えない画面() {
    Page visitor = open(PHONE_WIDTH);
    visitor.navigate("/unknown");
    inspect("見つからない画面", visitor);
    visitor.navigate("/error");
    inspect("失敗の画面", visitor);
    Page florist = open(DESKTOP_WIDTH, testAccounts.loggedInStaff(Role.FLORIST));
    florist.navigate("/staff/orders");
    inspect("使えない画面", florist);
    softly.assertAll();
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

  /** 誤りの知らせは、画面を開いたときにそこへ移り、すぐに読み上げられる形にします。 */
  private void inspectError(String screen, Page page) {
    Locator alert = page.getByRole(AriaRole.ALERT);
    assertThat(alert).isVisible();
    assertThat(alert).isFocused();
    assertThat(page.title()).startsWith("誤り：");
    inspect(screen + "（誤り）", page);
  }

  private void inspect(String screen, Page page) {
    page.waitForLoadState();
    softly
        .assertThat(new AxeBuilder(page).analyze().getViolations())
        .as(screen + " の axe の違反")
        .extracting(rule -> rule.getId() + " " + rule.getNodes().getFirst().getHtml())
        .isEmpty();
    softly
        .assertThat(page.evaluate("document.documentElement.scrollWidth - innerWidth"))
        .as(screen + " の横にはみ出した幅")
        .isEqualTo(0);
    softly.assertThat(page.locator("h1").count()).as(screen + " の h1 の数").isEqualTo(1);
    // 見た目（mockups.html の緑）が付いていること
    softly
        .assertThat(
            page.locator(".primary, .brand").first().evaluate("e => getComputedStyle(e).color"))
        .as(screen + " の見た目")
        .isIn("rgb(22, 68, 49)", "rgb(255, 255, 255)");
  }
}
