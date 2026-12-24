package com.bouquet;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.accounts.screen.Credentials;
import com.bouquet.shared.Role;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.HttpBrowser;
import com.bouquet.testing.HttpBrowser.Page;
import com.bouquet.testing.TestAccounts;
import com.bouquet.testing.TestShop;
import java.util.Arrays;
import java.util.List;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;

/** 役割に応じたメニュー、最初の画面、使えない画面（S-13）を確かめます（BR12.1〜BR12.3、NFR5.10、NFR5.13）。 */
@Tag("u2")
class RoleScreenTest extends DatabaseTest {

  private static final String UNAVAILABLE = "この画面は使えません";
  private static final Pattern MENU = Pattern.compile("data-testid=\"menu-([^\"]+)\"");

  @Autowired private TestAccounts testAccounts;
  @Autowired private TestShop shop;

  @ParameterizedTest
  @CsvSource({
    "ORDER_CLERK, /staff/orders, S-03 S-07",
    "PURCHASER, /staff/items, S-04 S-06 S-07",
    "FLORIST, /staff/bouquets, S-05",
    "FLORIST PURCHASER, /staff/items, S-04 S-05 S-06 S-07",
    "FLORIST ORDER_CLERK, /staff/orders, S-03 S-05 S-07",
    "FLORIST ORDER_CLERK PURCHASER, /staff/orders, S-03 S-04 S-05 S-06 S-07"
  })
  void 役割で使える画面だけをメニューに決まった順で出し_最初の画面を開く(String roles, String first, String menu) {
    Credentials staff = testAccounts.staff("staff@example.com", rolesIn(roles));
    HttpBrowser browser = new HttpBrowser(port);

    Page loggedIn =
        browser.post("/staff/login", "email", staff.email(), "password", staff.password());

    assertThat(loggedIn.location()).isEqualTo(first);
    assertThat(menuOf(browser.get(first))).containsExactly(menu.split(" "));
  }

  @ParameterizedTest
  @CsvSource({
    "PURCHASER, /staff/orders, /staff/items, 単品へ戻る",
    "FLORIST, /staff/items, /staff/bouquets, 花束へ戻る",
    "FLORIST, /staff/items/new, /staff/bouquets, 花束へ戻る",
    "ORDER_CLERK, /staff/bouquets/new, /staff/orders, 受注へ戻る"
  })
  void 役割で使えない画面は_403_で_元の内容を出さずに_使える最初の画面へ案内する(
      Role role, String opened, String back, String button) {
    shop.item("himitsu-tanpin");
    shop.orders(1);

    Page page = staff(role).get(opened);

    assertThat(page.status()).isEqualTo(403);
    assertThat(page.body())
        .contains(UNAVAILABLE, "あなたの役割では、この画面を開けません。必要なときは、店の担当者に相談してください。")
        .containsPattern("<a[^>]*href=\"" + back + "\"[^>]*data-testid=\"back\"[^>]*>" + button)
        .doesNotContain("himitsu-tanpin", "00001", "保存する");
  }

  @Test
  void 役割で使えない送信も_何も保存せずに_使えない画面になる() {
    Page page = staff(Role.FLORIST).post("/staff/items", "name", "himitsu-tanpin");

    assertThat(page.status()).isEqualTo(403);
    assertThat(page.body()).contains(UNAVAILABLE).doesNotContain("himitsu-tanpin");
    assertThat(countOf("catalog.item")).isZero();
  }

  @Test
  void 使える画面が_1_つもなければ_戻るボタンもメニューも出さない() {
    Credentials none = testAccounts.staff("none@example.com");
    HttpBrowser browser = new HttpBrowser(port);

    Page page = browser.post("/staff/login", "email", none.email(), "password", none.password());

    assertThat(page.status()).isEqualTo(403);
    assertThat(page.body()).contains(UNAVAILABLE).doesNotContain("data-testid=\"back\"");
    assertThat(menuOf(page)).isEmpty();
    // この画面はログインの応答で出すので、新しい印でログアウトできることも確かめる
    assertThat(browser.post("/staff/logout").status()).isEqualTo(302);
  }

  @Test
  void ログインの後の戻り先が役割に合わなければ_使えない画面を出す() {
    Credentials florist = testAccounts.staff("hana@example.com", Role.FLORIST);
    HttpBrowser browser = new HttpBrowser(port);

    Page loggedIn =
        browser.post(
            "/staff/login",
            "return",
            "/staff/orders",
            "email",
            florist.email(),
            "password",
            florist.password());

    assertThat(loggedIn.location()).isEqualTo("/staff/orders");
    assertThat(browser.get(loggedIn.location()).status()).isEqualTo(403);
  }

  @Test
  void 役割を変えるか停止すると_次の操作から変わる() {
    HttpBrowser browser = staff(Role.FLORIST);
    assertThat(menuOf(browser.get("/staff/bouquets/new"))).containsExactly("S-05");

    jdbc.update("update accounts.staff_role set role = 'ORDER_CLERK'");
    assertThat(browser.get("/staff/bouquets/new").status()).isEqualTo(403);
    assertThat(menuOf(browser.get("/staff/orders"))).containsExactly("S-03", "S-07");

    jdbc.update("update accounts.staff_member set active = false");
    assertThat(browser.get("/staff/orders").location())
        .isEqualTo("/staff/login?return=%2Fstaff%2Forders");
  }

  private HttpBrowser staff(Role role) {
    return new HttpBrowser(port).withSession(testAccounts.loggedInStaff(role));
  }

  private static Role[] rolesIn(String names) {
    return Arrays.stream(names.split(" ")).map(Role::valueOf).toArray(Role[]::new);
  }

  private static List<String> menuOf(Page page) {
    return MENU.matcher(page.body()).results().map((MatchResult item) -> item.group(1)).toList();
  }
}
