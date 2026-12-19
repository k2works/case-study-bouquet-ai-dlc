package com.bouquet;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.microsoft.playwright.Page;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** 会員登録の欄ごとの誤り、登録済みの案内、利用目的を確かめます（AC2.2.2〜AC2.2.5、BR8.1〜BR8.3、NFR2.7、NFR6.8）。 */
@Tag("u2")
class RegistrationErrorsTest extends BrowserTest {

  private static final String RETURN = "?return=%2Forders%2Fnew%3FbouquetId%3D1";

  @Test
  void 四つの欄を空のまま送ると_欄ごとに理由を出し_最初の欄へ移る() {
    Page page = open(PHONE_WIDTH);
    page.navigate("/register");

    page.getByTestId("register").click();

    assertThat(page.getByTestId("alert")).hasText("4 か所を直してください。");
    assertThat(page.getByTestId("name-error")).hasText("お名前を入力してください。");
    assertThat(page.getByTestId("email-error")).hasText("メールアドレスを入力してください。");
    assertThat(page.getByTestId("phone-error")).hasText("電話番号を入力してください。");
    assertThat(page.getByTestId("password-error")).hasText("パスワードを入力してください。");
    assertThat(page.getByTestId("name")).isFocused();
    // 読み上げでは、欄の説明の後に理由が読まれる
    assertThat(page.getByTestId("password")).hasAccessibleDescription("12 文字以上 パスワードを入力してください。");
    assertThat(page.getByTestId("password")).hasAttribute("aria-invalid", "true");
  }

  @ParameterizedTest
  @CsvSource({
    "email, taro, メールアドレスの形で入力してください。例：name@example.com",
    "phone, 000-0000-0001-0000-0000, 20 文字以内で入力してください。",
    "password, rei-no-aiko, パスワードは 12 文字以上で入力してください。"
  })
  void 一つの欄だけを誤ると_その欄だけに理由を出し_ほかの入力は残る(String field, String text, String reason) {
    Page page = open(PHONE_WIDTH);
    page.navigate("/register");
    fill(page);
    page.getByTestId(field).fill(text);

    page.getByTestId("register").click();

    assertThat(page.getByTestId("alert")).hasText("1 か所を直してください。");
    assertThat(page.getByTestId(field + "-error")).hasText(reason);
    assertThat(page.locator(".err")).hasCount(1);
    assertThat(page.getByTestId(field)).isFocused();
    assertThat(page.getByTestId("name")).hasValue("例 太郎");
    assertThat(page.getByTestId("password")).hasValue("");
    assertThat(countOf("accounts.customer")).isZero();
  }

  @Test
  void 長すぎると_上限の文字数を知らせる() {
    Page page = open(PHONE_WIDTH);
    page.navigate("/register");
    fill(page);
    page.getByTestId("name").fill("あ".repeat(101));
    page.getByTestId("phone").fill("0".repeat(21));

    page.getByTestId("register").click();

    assertThat(page.getByTestId("alert")).hasText("2 か所を直してください。");
    assertThat(page.getByTestId("name-error")).hasText("100 文字以内で入力してください。");
    assertThat(page.getByTestId("phone-error")).hasText("20 文字以内で入力してください。");
  }

  @Test
  void 登録済みのメールアドレスなら_ログインへ案内し_選んだ花束を引き継ぐ() {
    shop.bouquet("記念日のバラ", 5000);
    testAccounts.customer("例 花子", "taro@example.com");
    Page page = open(PHONE_WIDTH);
    page.navigate("/register" + RETURN);
    fill(page);

    page.getByTestId("register").click();

    assertThat(page.getByTestId("email-error")).hasText("このメールアドレスは、すでに登録されています。");
    assertThat(page.getByTestId("email")).isFocused();
    assertThat(page.getByTestId("email")).hasValue("taro@example.com");
    assertThat(main(page)).not().containsText("例 花子");
    page.getByTestId("login-link").click();
    assertPath(page, "/login" + RETURN);
    assertThat(main(page)).containsText("「記念日のバラ」の注文に進むには、ログインしてください。");
  }

  @Test
  void 個人情報の利用目的を_登録ボタンの前に出し_誤りの後も残す() {
    Page page = open(PHONE_WIDTH);
    page.navigate("/register");

    assertPurposeBeforeButton(page);
    page.getByTestId("register").click();
    assertThat(page.getByTestId("alert")).isVisible();
    assertPurposeBeforeButton(page);
  }

  private static void assertPurposeBeforeButton(Page page) {
    assertThat(page.getByTestId("purpose")).hasText("個人情報の利用目的 ご注文の受け付け、お届け、ご連絡のために使います。");
    double purpose = page.getByTestId("purpose").boundingBox().y;
    assertThat(purpose).isLessThan(page.getByTestId("register").boundingBox().y);
  }

  private static void fill(Page page) {
    page.getByTestId("name").fill("例 太郎");
    page.getByTestId("email").fill("taro@example.com");
    page.getByTestId("phone").fill("000-0000-0001");
    page.getByTestId("password").fill("rei-no-aikotoba");
  }
}
