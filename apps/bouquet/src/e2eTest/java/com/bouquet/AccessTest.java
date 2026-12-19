package com.bouquet;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.bouquet.accounts.screen.Credentials;
import com.bouquet.shared.Role;
import com.microsoft.playwright.Page;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** ログインして注文へ戻ること、ほかの人の注文が見えないこと、役割が違う人の行き先を確かめます（AC2.3.1、AC5.2.3、AC5.2.4）。 */
@Tag("u1")
class AccessTest extends BrowserTest {

  @Test
  void 会員がログインすると_選んだ花束の注文へ戻る() {
    Credentials taro = testAccounts.customer("例 太郎", "taro@example.com");
    shop.bouquet("季節のブーケ", 3500);
    shop.bouquet("記念日のバラ", 5000);
    Page page = open(PHONE_WIDTH);
    page.navigate("/");

    page.getByTestId("bouquet").nth(1).getByTestId("order").click();
    page.getByTestId("email").fill(taro.email());
    page.getByTestId("password").fill("chigau-aikotoba");
    page.getByTestId("login").click();
    assertThat(page.getByTestId("alert")).hasText("メールアドレスまたはパスワードが違います。");
    assertThat(page.getByTestId("email")).hasValue(taro.email());
    assertThat(page.getByTestId("password")).hasValue("");
    page.getByTestId("password").fill(taro.password());
    page.getByTestId("login").click();

    assertPath(page, "/orders/new?bouquetId=2");
    assertThat(page.getByTestId("bouquet")).hasText("記念日のバラ　5,000 円（税込み）");
    assertThat(page.getByTestId("customer-name")).hasText("例 太郎 さん");
  }

  @Test
  void ほかの得意先の注文は_見つからないと出る() {
    long bouquetId = shop.bouquet("記念日のバラ", 5000);
    Page taro = open(PHONE_WIDTH, testAccounts.loggedInCustomer());
    taro.navigate("/orders/new?bouquetId=" + bouquetId);
    fillOrder(taro);
    taro.getByTestId("to-confirm").click();
    taro.getByTestId("place-order").click();
    assertPath(taro, "/orders/00001");

    Page jiro = open(PHONE_WIDTH, testAccounts.loggedInCustomer("例 次郎", "jiro@example.com"));
    jiro.navigate("/orders/00001");

    assertThat(main(jiro)).containsText("ページが見つかりません");
    assertThat(main(jiro)).not().containsText("例 花子");
    jiro.getByTestId("next").click();
    assertPath(jiro, "/");
  }

  @Test
  void 役割が違うスタッフには使えないと出し_得意先はスタッフのログインへ移す() {
    Page florist = open(DESKTOP_WIDTH, testAccounts.loggedInStaff(Role.FLORIST));
    florist.navigate("/staff/orders");
    assertThat(main(florist)).containsText("この画面は使えません");
    florist.navigate("/staff/items");
    assertThat(main(florist)).containsText("この画面は使えません");
    florist.getByTestId("menu-S-05b").click();
    assertThat(main(florist)).containsText("先に単品を登録してください。");

    Page customer = open(DESKTOP_WIDTH, testAccounts.loggedInCustomer());
    customer.navigate("/staff/orders");
    assertPath(customer, "/staff/login?return=%2Fstaff%2Forders");
  }
}
