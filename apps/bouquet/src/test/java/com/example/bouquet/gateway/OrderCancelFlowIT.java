package com.example.bouquet.gateway;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.inventoryprojection.application.InventoryProjection;
import com.example.bouquet.inventoryprojection.application.MaterialProjection.DayFigure;
import com.example.bouquet.screen.Browsers;
import com.microsoft.playwright.Page;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** 受注の取り消しの通しの流れ（AC7.1.1 から AC7.1.4）。S3 の出庫予定を見てから、S2 で取り消し、S2 の目印と S3 の出庫予定までをつなぐ。 */
@Tag("u9")
@DisplayName("受注の取り消しの通しの流れ")
class OrderCancelFlowIT extends EntryTestApp {

  private static final ZoneId TOKYO = ZoneId.of("Asia/Tokyo");

  @Autowired InventoryProjection projection;

  @Test
  @DisplayName("ログインしたスタッフが S2 で受注を選んで取り消すと、「取り消し」の目印と取り消した日時が出てボタンがなくなり、S3 の出荷日の出庫予定がその分だけ減る")
  void cancelsOrderEndToEnd() {
    String mark = UUID.randomUUID().toString().substring(0, 8);
    String materialName = "通しで取り消す花束 " + mark + "の花材";
    String bouquetId = registerBouquet("通しで取り消す花束 " + mark, "4");
    String loginName = "cancel-flow-" + mark;
    String password = registerStaff(loginName);
    OffsetDateTime now = OffsetDateTime.now(TOKYO).truncatedTo(ChronoUnit.SECONDS);
    LocalDate shipping = now.toLocalDate().plusDays(2);
    String number = placeOrder(bouquetId, shipping, now);

    try (Browsers browsers = Browsers.open("chrome")) {
      Page page = browsers.newPage(1280);
      page.navigate(url("/staff/login"));
      page.getByTestId("login-name").fill(loginName);
      page.getByTestId("login-password").fill(password);
      page.getByTestId("login-submit").click();
      page.waitForURL(url("/staff/orders"));
      long before = demandOn(page, materialName, shipping);

      page.navigate(url("/staff/orders?shippingDate=" + shipping));
      page.getByTestId("order-row")
          .filter(new com.microsoft.playwright.Locator.FilterOptions().setHasText(number))
          .locator("a")
          .click();
      assertThat(page.getByTestId("order-detail-heading")).hasText("受注 " + number + " の内容");
      page.getByTestId("order-cancel").click();
      page.getByTestId("cancel-confirm").click();

      assertThat(page.getByTestId("cancel-notice"))
          .hasText("受注 " + number + " を取り消しました。在庫推移の出庫予定からも除きました");
      assertThat(page.getByTestId("order-detail").locator(".status-mark")).hasText("取り消し");
      assertThat(page.getByTestId("order-cancelled-at"))
          .hasText(java.util.regex.Pattern.compile("\\d{1,2}/\\d{1,2} \\d{2}:\\d{2}"));
      assertThat(page.getByTestId("order-cancel")).hasCount(0);

      assertThat(demandOn(page, materialName, shipping)).isEqualTo(before - 4);
    }
  }

  /** S3 を開き直し、花材の、決めた日の出庫予定を読む（U8 の PhoneOrderFlowIT と同じ読み方。Q25）。 */
  private long demandOn(Page page, String materialName, LocalDate date) {
    page.getByTestId("menu-projection").click();
    assertThat(page.locator("h1")).hasText("在庫推移");
    return projection.getProjection(7, false, OffsetDateTime.now(TOKYO)).materials().stream()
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
