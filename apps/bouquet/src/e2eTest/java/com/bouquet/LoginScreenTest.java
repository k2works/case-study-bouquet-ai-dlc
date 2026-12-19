package com.bouquet;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.accounts.screen.Credentials;
import com.bouquet.shared.Role;
import com.bouquet.testing.TestClock;
import com.microsoft.playwright.Page;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * ログインの失敗と停止、ログアウトを、画面から通します。
 *
 * <p>AC2.3.2〜AC2.3.4、AC2.3.6、AC5.1.2、AC5.1.4、AC5.1.5、BR9.1、BR11.1、NFR6.7 を確かめます。
 */
@Tag("u2")
class LoginScreenTest extends BrowserTest {

  private static final String STOPPED = "続けて失敗したため、ログインを止めています。15 分ほどたってから、もう一度お試しください。";

  @ParameterizedTest
  @CsvSource({"/login, customer-name", "/staff/login, operator-name"})
  void 五回続けて失敗すると止まり_十五分たつとログインできる(String path, String name) {
    Credentials credentials =
        path.startsWith("/staff")
            ? testAccounts.staff("zenbu@example.com", Role.values())
            : testAccounts.customer("例 花子", "hanako@example.com");
    Page page = open(DESKTOP_WIDTH);
    page.navigate(path);

    for (int i = 1; i <= 4; i++) {
      login(page, new Credentials(credentials.email(), "chigau-aikotoba"));
      assertThat(page.getByTestId("alert")).hasText("メールアドレスまたはパスワードが違います。");
      assertThat(page.getByTestId("email")).hasValue(credentials.email());
      assertThat(page.getByTestId("password")).hasValue("");
    }
    login(page, new Credentials(credentials.email(), "chigau-aikotoba"));
    assertThat(page.getByTestId("alert")).hasText(STOPPED);
    login(page, credentials);
    assertThat(page.getByTestId("alert")).hasText(STOPPED);

    testClock.set(TestClock.DEFAULT_NOW.plusMinutes(15));
    login(page, credentials);
    assertThat(page.getByTestId(name)).hasText("例 花子 さん");
  }

  @ParameterizedTest
  @ValueSource(strings = {"/login", "/staff/login"})
  void 空のまま送ると_欄ごとに理由を出し_失敗には数えない(String path) {
    Page page = open(DESKTOP_WIDTH);
    page.navigate(path);

    page.getByTestId("login").click();

    assertThat(page.getByTestId("alert")).hasText("2 か所を直してください。");
    assertThat(page.getByTestId("email-error")).hasText("メールアドレスを入力してください。");
    assertThat(page.getByTestId("password-error")).hasText("パスワードを入力してください。");
    assertThat(page.getByTestId("email")).isFocused();
    assertThat(countOf("accounts.login_failure")).isZero();
  }

  @Test
  void 得意先がログアウトして戻っても_前の画面の内容は出ない() {
    shop.bouquet("記念日のバラ", 5000);
    Page page = open(PHONE_WIDTH, testAccounts.loggedInCustomer());
    page.navigate("/orders/new?bouquetId=1");
    page.getByTestId("recipientName").fill("例 花子");

    page.getByTestId("logout").click();

    assertPath(page, "/?notice=logged-out");
    assertThat(page.getByTestId("notice")).hasText("ログアウトしました。");
    assertThat(page.getByTestId("to-login")).isVisible();
    assertThat(page.getByTestId("customer-name")).hasCount(0);
    page.goBack();
    assertPath(page, "/login?return=%2Forders%2Fnew%3FbouquetId%3D1");
    assertThat(page.locator("body")).not().containsText("例 太郎");
  }

  @Test
  void スタッフがログアウトして戻っても_前の画面の内容は出ない() {
    shop.item("赤バラ");
    Page page = open(DESKTOP_WIDTH, testAccounts.loggedInStaff(Role.PURCHASER));
    page.navigate("/staff/items");

    page.getByTestId("logout").click();

    assertPath(page, "/staff/login?notice=logged-out");
    assertThat(page.getByTestId("notice")).hasText("ログアウトしました。");
    page.goBack();
    assertPath(page, "/staff/login?return=%2Fstaff%2Fitems");
    assertThat(page.locator("body")).not().containsText("赤バラ");
  }

  @Test
  void JavaScript_を止めても_ログインと期限切れとログアウトができる() {
    shop.bouquet("記念日のバラ", 5000);
    Credentials taro = testAccounts.customer("例 太郎", "taro@example.com");
    Page page = open(PHONE_WIDTH, false);
    page.navigate("/");
    page.getByTestId("order").click();
    login(page, taro);
    assertPath(page, "/orders/new?bouquetId=1");
    assertThat(page.getByTestId("session-warning")).hasCount(0);

    testClock.set(TestClock.DEFAULT_NOW.plusHours(2));
    fillOrder(page);
    page.getByTestId("to-confirm").click();
    assertThat(page.getByTestId("notice")).hasText("時間がたったため、もう一度ログインしてください。");
    login(page, taro);
    assertPath(page, "/orders/new?bouquetId=1");
    assertThat(page.getByTestId("recipientName")).hasValue("");

    page.getByTestId("logout").click();
    assertThat(page.getByTestId("notice")).hasText("ログアウトしました。");
    assertThat(countOf("accounts.login_session")).isZero();
  }

  private static void login(Page page, Credentials credentials) {
    page.getByTestId("email").fill(credentials.email());
    page.getByTestId("password").fill(credentials.password());
    page.getByTestId("login").click();
  }
}
