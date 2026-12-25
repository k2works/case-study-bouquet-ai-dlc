package com.example.bouquet.gateway;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.screen.Browsers;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Route;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** S7 から受け付けたあとの、履歴とアドレスの値（RD60、NFR3.28、BR39.4）。受け付けの答えの S2 は、画面を入れ替えて示し、アドレスから知らせの値を除く。 */
@Tag("u8")
@DisplayName("電話の注文を受け付けたあとの履歴とアドレス")
class PhoneOrderHistoryIT extends EntryTestApp {

  private static final Pattern NUMBER = Pattern.compile("電話の注文 (A-\\d{4,}) を受け付けました");

  private String bouquetId;
  private String loginName;
  private String password;

  @BeforeEach
  void prepare() {
    bouquetId = registerBouquet("履歴を見る電話の花束 " + UUID.randomUUID().toString().substring(0, 8), "3");
    loginName = "phone-history-" + UUID.randomUUID().toString().substring(0, 8);
    password = registerStaff(loginName);
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("受け付けると、知らせに操作の場所が移り、アドレスから phoneOrder と differs が除かれ、読み直すと知らせのない S2 になる")
  void dropsNoticeValuesFromAddress(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = browsers.newPage(1280);
      String number = placeByPhone(page);

      assertThat(page).hasURL(url("/staff/orders?order=" + number));
      assertThat(Browsers.focused(page)).isEqualTo("phone-order-notice");

      page.reload();
      assertThat(page.getByTestId("phone-order-notice")).hasCount(0);
      assertThat(page.getByTestId("order-detail-heading")).hasText("受注 " + number + " の内容");
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("「戻る」で確認の画面が出て、「進む」で S2 が出る。進んだときもアドレスに phoneOrder がない")
  void goesBackToConfirmationAndForward(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = browsers.newPage(1280);
      String number = placeByPhone(page);

      page.goBack();
      assertThat(page.locator("h1")).hasText("電話の注文の内容を確かめる");
      page.goForward();
      assertThat(page.locator("h1")).hasText("受注一覧");
      assertThat(page).hasURL(url("/staff/orders?order=" + number));
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("入れ替えて示した S2 で、範囲の一部の入れ替えが失敗すると、選び方が元に戻る")
  void restoresChoicesAfterFailedPart(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = browsers.newPage(1280);
      placeByPhone(page);
      // 一部の入れ替えの答えが届かないようにする（Q24）
      page.route(address -> address.contains("scope=past"), Route::abort);

      // 答えが届かないと選び方は元に戻るので、check() ではなく押すだけにする（U9 の Q23）
      page.locator("#order-choice input[name=scope][value=past]").click();

      assertThat(page.getByTestId("orders-replace-failed")).isVisible();
      // 取り消しのフォームにも同じ名前の見えない欄があるので、範囲の選択欄に絞る（Q20）
      assertThat(page.locator("#order-choice input[name=scope][value=upcoming]")).isChecked();
    }
  }

  /** ログインし、S2 のボタンから S7 で 1 件受け付け、知らせの受注番号を返す。 */
  private String placeByPhone(Page page) {
    page.navigate(url("/staff/login"));
    page.getByTestId("login-name").fill(loginName);
    page.getByTestId("login-password").fill(password);
    page.getByTestId("login-submit").click();
    page.waitForURL(url("/staff/orders"));
    page.getByTestId("phone-order-new").click();
    page.getByTestId("phone-order-bouquet").selectOption(bouquetId);
    page.getByTestId("delivery-date")
        .selectOption(LocalDate.now(ZoneId.of("Asia/Tokyo")).plusDays(3).toString());
    page.getByTestId("recipient-name").fill("見本 履歴");
    page.getByTestId("recipient-address").fill("架空県見本市 1-2-3");
    page.getByTestId("recipient-phone").fill("000-0000-0006");
    page.getByTestId("customer-name").fill("見本 受付");
    page.getByTestId("customer-phone").fill("000-0000-0007");
    page.getByTestId("phone-order-confirm").click();
    assertThat(page.locator("h1")).hasText("電話の注文の内容を確かめる");
    page.getByTestId("phone-order-place").click();
    assertThat(page.getByTestId("phone-order-notice")).isVisible();
    Matcher number = NUMBER.matcher(page.getByTestId("phone-order-notice").textContent());
    assertThat(number.find()).isTrue();
    return number.group(1);
  }

  private String url(String path) {
    return "http://localhost:" + port + path;
  }
}
