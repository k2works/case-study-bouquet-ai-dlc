package com.example.bouquet.gateway;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.inventoryprojection.application.InventoryProjection;
import com.example.bouquet.inventoryprojection.application.MaterialProjection.DayFigure;
import com.example.bouquet.screen.Browsers;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** 電話の注文の通しの流れ（AC6.1.1、AC6.1.2）。S2 から S7 で受け付け、S2 の知らせと目印、S3 の出庫予定までをつなぐ。 */
@Tag("u8")
@DisplayName("電話の注文の通しの流れ")
class PhoneOrderFlowIT extends EntryTestApp {

  private static final Pattern NUMBER = Pattern.compile("電話の注文 (A-\\d{4,}) を受け付けました");

  @Autowired InventoryProjection projection;

  @Test
  @DisplayName("ログインしたスタッフが S2 から S7 で受け付けると、S2 に知らせと「電話」の目印が出て、S3 の出荷日の出庫予定が増え、読み直すと知らせが出ない")
  void placesPhoneOrderEndToEnd() {
    String mark = UUID.randomUUID().toString().substring(0, 8);
    String materialName = "通しの電話の花束 " + mark + "の花材";
    String bouquetId = registerBouquet("通しの電話の花束 " + mark, "5");
    String loginName = "phone-flow-" + mark;
    String password = registerStaff(loginName);
    LocalDate today = LocalDate.now(ZoneId.of("Asia/Tokyo"));
    LocalDate shipping = today.plusDays(2);

    try (Browsers browsers = Browsers.open("chrome")) {
      Page page = browsers.newPage(1280);
      page.navigate(url("/staff/login"));
      page.getByTestId("login-name").fill(loginName);
      page.getByTestId("login-password").fill(password);
      page.getByTestId("login-submit").click();
      page.waitForURL(url("/staff/orders"));
      long before = demandOn(page, materialName, shipping);

      page.navigate(url("/staff/orders"));
      page.getByTestId("phone-order-new").click();
      page.getByTestId("phone-order-bouquet").selectOption(bouquetId);
      page.getByTestId("delivery-date").selectOption(today.plusDays(3).toString());
      page.getByTestId("recipient-name").fill("見本 通し");
      page.getByTestId("recipient-address").fill("架空県見本市 8-9-10");
      page.getByTestId("recipient-phone").fill("000-0000-0014");
      page.getByTestId("customer-name").fill("見本 受付");
      page.getByTestId("customer-phone").fill("000-0000-0015");
      page.getByTestId("phone-order-confirm").click();
      page.getByTestId("phone-order-place").click();

      Locator notice = page.getByTestId("phone-order-notice");
      assertThat(notice).isVisible();
      Matcher number = NUMBER.matcher(notice.textContent());
      assertThat(number.find()).isTrue();
      assertThat(page.getByTestId("order-detail").locator(".channel-mark")).hasText("電話");

      assertThat(demandOn(page, materialName, shipping)).isEqualTo(before + 5);

      page.navigate(url("/staff/orders?order=" + number.group(1)));
      assertThat(page.getByTestId("phone-order-notice")).hasCount(0);
      assertThat(page.getByTestId("order-detail-heading"))
          .hasText("受注 " + number.group(1) + " の内容");
    }
  }

  /** S3 を開き直し、花材の、決めた日の出庫予定を読む（Q25）。S3 の表は見込みを示し、在庫が未入力の花材の出庫予定は文で示すので、数は S3 が使う在庫推移から読む。 */
  private long demandOn(Page page, String materialName, LocalDate date) {
    page.getByTestId("menu-projection").click();
    assertThat(page.locator("h1")).hasText("在庫推移");
    return projection
        .getProjection(7, false, OffsetDateTime.now(ZoneId.of("Asia/Tokyo")))
        .materials()
        .stream()
        .filter(material -> material.name().equals(materialName))
        .flatMap(material -> material.days().stream())
        .filter(day -> day.date().equals(date))
        .mapToLong(DayFigure::demand)
        .sum();
  }

  private String url(String path) {
    return "http://localhost:" + port + path;
  }
}
