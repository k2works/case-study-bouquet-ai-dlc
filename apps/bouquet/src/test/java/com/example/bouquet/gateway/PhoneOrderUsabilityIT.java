package com.example.bouquet.gateway;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.ordering.application.OrderChannel;
import com.example.bouquet.ordering.application.OrderCheckResult;
import com.example.bouquet.ordering.application.OrderInput;
import com.example.bouquet.ordering.application.PlacementResult;
import com.example.bouquet.productcatalog.application.ListedBouquetView;
import com.example.bouquet.screen.Browsers;
import com.microsoft.playwright.Page;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** S7 と、S2 の知らせと目印の使いやすさ（BR41.5、RD62、NFR9.23、NFR10.12）。 */
@Tag("u8")
@DisplayName("S7 と S2 の知らせの使いやすさ")
class PhoneOrderUsabilityIT extends EntryTestApp {

  private static final int WIDE = 1280;
  private static final int NARROW = 768;
  private static final Path SCREENS = Path.of("target", "u8-screens");

  private final LocalDate today = LocalDate.now(ZoneId.of("Asia/Tokyo"));
  private String bouquetId;
  private String loginName;
  private String password;

  @BeforeEach
  void prepare() {
    String mark = UUID.randomUUID().toString().substring(0, 8);
    bouquetId = registerBouquet("使いやすさを見る電話の花束 " + mark, "3");
    loginName = "phone-usable-" + mark;
    password = registerStaff(loginName);
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("S7 の入力（誤りなし、9 か所の誤り）、確認、断り、花束がないとき、S2 の 4 つの知らせと目印で、axe の違反がない（NFR9.23）")
  void showsEveryStateAccessibly(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = browsers.newPage(WIDE);
      logIn(page);
      page.navigate(url("/staff/phone-orders/new"));
      checkAndShoot(page, channel, "s7-entry");

      fillWrongly(page);
      page.getByTestId("phone-order-confirm").click();
      assertThat(page.getByTestId("error-list").locator("li")).hasCount(9);
      checkAndShoot(page, channel, "s7-entry-9-errors");

      page.navigate(url("/staff/phone-orders/new"));
      fill(page);
      page.getByTestId("phone-order-confirm").click();
      assertThat(page.locator("h1")).hasText("電話の注文の内容を確かめる");
      checkAndShoot(page, channel, "s7-confirmation");

      database
          .sql("UPDATE bouquet SET price = 6000 WHERE bouquet_id = :id")
          .param("id", bouquetId)
          .update();
      page.getByTestId("phone-order-place").click();
      assertThat(page.getByTestId("phone-order-refusal")).isVisible();
      checkAndShoot(page, channel, "s7-refusal");

      whileNothingListed(() -> {
        page.navigate(url("/staff/phone-orders/new"));
        assertThat(page.getByTestId("no-bouquets")).isVisible();
        checkAndShoot(page, channel, "s7-no-bouquets");
        return null;
      });

      String number = place(OrderChannel.PHONE);
      for (String values : List.of("phoneOrder=placed", "phoneOrder=resent&differs=yes")) {
        page.navigate(url("/staff/orders?order=" + number + "&" + values));
        assertThat(page.getByTestId("phone-order-notice")).isVisible();
        checkAndShoot(
            page, channel, "s2-notice-" + (values.contains("resent") ? "resent" : "placed"));
      }
      whileOrderListBreaks(() -> {
        page.navigate(url("/staff/orders?order=" + number + "&phoneOrder=placed"));
        assertThat(page.getByTestId("phone-order-notice")).isVisible();
        checkAndShoot(page, channel, "s2-notice-list-failed");
        return null;
      });
      whileOrderReadingBreaks(() -> {
        page.navigate(url("/staff/orders?order=" + number + "&phoneOrder=placed"));
        assertThat(page.getByTestId("phone-order-notice")).isVisible();
        checkAndShoot(page, channel, "s2-notice-detail-failed");
        return null;
      });
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("幅 1,280 と 768 で、S7 を横に動かさずに使え、欄が縦 1 列に並ぶ。200% に拡大すると狭い幅の並びになる（RD62、NFR10.12）")
  void fitsWideAndNarrowScreens(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      for (int width : List.of(WIDE, NARROW, WIDE / 2)) {
        Page page = browsers.newPage(width);
        logIn(page);
        page.navigate(url("/staff/phone-orders/new"));
        Browsers.assertNoSidewaysScroll(page);
        assertOneColumn(page);
        fill(page);
        page.getByTestId("phone-order-confirm").click();
        assertThat(page.locator("h1")).hasText("電話の注文の内容を確かめる");
        Browsers.assertNoSidewaysScroll(page);
        page.context().close();
      }
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("「電話」の札は文字で示し、色だけで見分けさせない（BR41.2）")
  void marksWithText(String channel) {
    String number = place(OrderChannel.PHONE);
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = browsers.newPage(WIDE);
      logIn(page);
      page.navigate(url("/staff/orders?order=" + number));
      assertThat(page.getByTestId("order-detail").locator(".channel-mark")).hasText("電話");
      assertThat(page.getByTestId("order-mark").locator(".channel-mark").first()).hasText("電話");
    }
  }

  /** axe の違反がないことを確かめ、人が見て確かめるため（NFR9.24）、幅 1,280 と 768 の画面の写真を {@code target/u8-screens/} に残す。 */
  private static void checkAndShoot(Page page, String channel, String state) {
    Browsers.assertAccessible(page);
    int height = page.viewportSize().height;
    for (int width : List.of(WIDE, NARROW)) {
      page.setViewportSize(width, height);
      page.screenshot(
          new Page.ScreenshotOptions()
              .setPath(SCREENS.resolve(channel + "-" + state + "-" + width + ".png"))
              .setFullPage(true));
    }
    page.setViewportSize(WIDE, height);
  }

  /** 欄の左の端がそろい、縦に 1 列で並ぶことを確かめる。 */
  private static void assertOneColumn(Page page) {
    @SuppressWarnings("unchecked")
    List<Number> lefts =
        (List<Number>)
            page.evaluate(
                "[...document.querySelectorAll('form[data-checks-entry] .field')]"
                    + ".map((field) => field.getBoundingClientRect().left)");
    assertThat(lefts).hasSize(9);
    assertThat(lefts.stream().map(Number::intValue).distinct()).hasSize(1);
  }

  private void logIn(Page page) {
    page.navigate(url("/staff/login"));
    page.getByTestId("login-name").fill(loginName);
    page.getByTestId("login-password").fill(password);
    page.getByTestId("login-submit").click();
    page.waitForURL(url("/staff/orders"));
  }

  private void fill(Page page) {
    page.getByTestId("phone-order-bouquet").selectOption(bouquetId);
    page.getByTestId("delivery-date").selectOption(today.plusDays(3).toString());
    page.getByTestId("recipient-name").fill("見本 使いやすさ");
    page.getByTestId("recipient-address").fill("架空県見本市 3-4-5");
    page.getByTestId("recipient-phone").fill("000-0000-0010");
    page.getByTestId("customer-name").fill("見本 受付");
    page.getByTestId("customer-phone").fill("000-0000-0011");
  }

  /** 9 か所すべてが誤りになる入力（花束、届け日、2 つの名前と住所は空）。画面の確かめで止まらないように、決まりの印を外して送る。 */
  private static void fillWrongly(Page page) {
    page.evaluate(
        "document.querySelector('form[data-checks-entry]').removeAttribute('data-checks-entry')");
    page.getByTestId("recipient-phone").fill("123");
    page.getByTestId("customer-phone").fill("123");
    page.getByTestId("customer-email").fill("not-an-address");
    page.getByTestId("message").fill("M".repeat(201));
  }

  /** 「出す」の花束を、操作の間だけ 1 つもない状態にする。 */
  private <T> T whileNothingListed(Supplier<T> operation) {
    List<String> listed =
        catalog.listListedBouquets().stream().map(ListedBouquetView::bouquetId).toList();
    database.sql("UPDATE bouquet SET listed = FALSE").update();
    try {
      return operation.get();
    } finally {
      listed.forEach(id ->
          database
              .sql("UPDATE bouquet SET listed = TRUE WHERE bouquet_id = :id")
              .param("id", id)
              .update());
    }
  }

  private String place(OrderChannel channel) {
    OffsetDateTime now = OffsetDateTime.now(ZoneId.of("Asia/Tokyo"));
    OrderInput input =
        new OrderInput(
            bouquetId,
            today.plusDays(3).toString(),
            new OrderInput.RecipientInput("見本 札", "架空県見本市 5-6-7", "000-0000-0012"),
            "",
            new OrderInput.CustomerInput("見本 受付", "000-0000-0013", ""));
    OrderCheckResult.Ok checked = (OrderCheckResult.Ok) ordering.checkOrder(input, now);
    PlacementResult.Placed placed =
        (PlacementResult.Placed)
            ordering.placeOrder(
                input,
                checked.quote(),
                UUID.randomUUID().toString().replace("-", ""),
                channel,
                now);
    return placed.orderNumber();
  }

  private String url(String path) {
    return "http://localhost:" + port + path;
  }
}
