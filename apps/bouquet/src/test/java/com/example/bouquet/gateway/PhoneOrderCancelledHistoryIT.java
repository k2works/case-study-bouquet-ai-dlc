package com.example.bouquet.gateway;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.screen.Browsers;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Page;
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

/**
 * S7 から送り直して、取り消した受注が返ったときの画面（BR45.8、RD68、NFR3.32、W53）。同じログインの同じブラウザーの文脈に 2
 * つのページを開き、元のページで受け付けたまま、別のページでその受注を取り消す（Q14（NFR Design））。
 */
@Tag("u9")
@DisplayName("S7 から送り直して、取り消した受注が返ったときの画面")
class PhoneOrderCancelledHistoryIT extends EntryTestApp {

  private static final Pattern NUMBER = Pattern.compile("電話の注文 (A-\\d{4,}) を受け付けました");

  private String bouquetId;
  private String loginName;
  private String password;

  @BeforeEach
  void prepare() {
    String mark = UUID.randomUUID().toString().substring(0, 8);
    bouquetId = registerBouquet("送り直す電話の花束 " + mark, "3");
    loginName = "phone-cancelled-" + mark;
    password = registerStaff(loginName);
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("別のページで取り消したあと、元のページで「戻る」から押し直すと、受注は増えず、取り消されていると伝え、そこに操作の場所が移る")
  void tellsCancelledOnResend(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      BrowserContext context = browsers.newContext(1280);
      Page original = context.newPage();
      String number = placeByPhone(original);
      Page other = context.newPage();
      other.navigate(url("/staff/orders?order=" + number));
      other.getByTestId("order-cancel").click();
      other.getByTestId("cancel-confirm").click();
      assertThat(other.getByTestId("cancel-notice")).containsText("を取り消しました");
      long orders = orderCount();

      original.bringToFront();
      original.goBack();
      assertThat(original.locator("h1")).hasText("電話の注文の内容を確かめる");
      original.getByTestId("phone-order-place").click();

      assertThat(original.getByTestId("phone-order-notice"))
          .hasText(
              "受注 " + number + " は取り消されています。この内容は受け付けていません。新しく受け付けるときは、「電話の注文を入力する」から入力し直してください");
      assertThat(original.getByTestId("phone-order-notice")).hasClass("notice error");
      assertThat(Browsers.focused(original)).isEqualTo("phone-order-notice");
      assertThat(orderCount()).isEqualTo(orders);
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
    page.getByTestId("recipient-name").fill("見本 取消");
    page.getByTestId("recipient-address").fill("架空県見本市 1-2-3");
    page.getByTestId("recipient-phone").fill("000-0000-0008");
    page.getByTestId("customer-name").fill("見本 受付");
    page.getByTestId("customer-phone").fill("000-0000-0009");
    page.getByTestId("phone-order-confirm").click();
    assertThat(page.locator("h1")).hasText("電話の注文の内容を確かめる");
    page.getByTestId("phone-order-place").click();
    assertThat(page.getByTestId("phone-order-notice")).isVisible();
    Matcher number = NUMBER.matcher(page.getByTestId("phone-order-notice").textContent());
    assertThat(number.find()).isTrue();
    return number.group(1);
  }

  private long orderCount() {
    return database.sql("SELECT COUNT(*) FROM orders").query(Long.class).single();
  }

  private String url(String path) {
    return "http://localhost:" + port + path;
  }
}
