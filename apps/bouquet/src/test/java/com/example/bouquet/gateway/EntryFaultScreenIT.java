package com.example.bouquet.gateway;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.example.bouquet.screen.Browsers;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Route;
import com.microsoft.playwright.options.SelectOption;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * 故障と、送っている間と、notOrderable の状態の axe の検査（NFR9.13）。故障させる部品は試験のアプリにしかないので、画面の試験だが、試験のアプリの上で動かす。花束が 0
 * 件の状態は OrderScreenIT、8 つの欄の誤り、quoteChanged、deliveryDateOutOfRange は EntryFlowScreenIT が検査する。
 */
@Tag("u4")
@DisplayName("C1 から C3 の、故障と送っている間と notOrderable の状態の使いやすさ")
class EntryFaultScreenIT extends EntryTestApp {

  private static final String PLACE = "**/order/place";

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName(
      "読み込めない C1、送っている間の C3、送れなかった C3、戻れなかった C3、notOrderable の C3 は、どれも axe の違反がなく、幅 375 で横に動かさずに見られる")
  void showsFaultStatesAccessibly(String channel) {
    String bouquetId =
        registerBouquet("検査の花束 " + UUID.randomUUID().toString().substring(0, 8), "5");
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = browsers.newPage(1280);
      whileBouquetListBreaks(() -> {
        page.navigate("http://localhost:" + port + "/");
        assertThat(page.getByTestId("save-problem")).containsText("花束を読み込めませんでした。もう一度お試しください");
        assertUsable(page);
        return null;
      });

      goToConfirmation(page, bouquetId);
      // 確定の答えを止めておき、送っている間の様子を検査する
      AtomicReference<Route> held = new AtomicReference<>();
      page.route(PLACE, held::set);
      page.getByTestId("order-place").click();
      assertThat(page.getByTestId("order-place")).hasText("送信しています…");
      assertThat(page.getByTestId("order-status")).hasText("送信しています…");
      assertUsable(page);
      held.get().abort();
      assertThat(page.getByTestId("order-unknown")).isVisible();
      page.unrouteAll();

      whileOrderSavingBreaks(() -> {
        page.getByTestId("order-place").click();
        assertThat(page.getByTestId("save-problem")).containsText("注文を送れませんでした");
        assertUsable(page);
        return null;
      });

      whileBouquetReadingBreaks(() -> {
        page.getByTestId("order-edit").click();
        assertThat(page.getByTestId("save-problem")).containsText("入力の画面を開けませんでした。もう一度お試しください");
        assertUsable(page);
        return null;
      });

      database
          .sql("UPDATE bouquet SET listed = FALSE WHERE bouquet_id = :id")
          .param("id", bouquetId)
          .update();
      page.getByTestId("order-place").click();
      assertThat(page.getByTestId("order-refusal")).isVisible();
      assertUsable(page);
    }
  }

  private void goToConfirmation(Page page, String bouquetId) {
    page.navigate("http://localhost:" + port + "/order?bouquetId=" + bouquetId);
    page.getByTestId("delivery-date").selectOption(new SelectOption().setIndex(1));
    page.getByTestId("recipient-name").fill("届け先の目印");
    page.getByTestId("recipient-address").fill("架空県見本市見本町 1-2-3");
    page.getByTestId("recipient-phone").fill("000-0000-0000");
    page.getByTestId("customer-name").fill("注文者の目印");
    page.getByTestId("customer-phone").fill("000-0000-0001");
    page.getByTestId("order-confirm").click();
    assertThat(page.locator("h1")).hasText("内容を確認する");
  }

  private static void assertUsable(Page page) {
    for (int width : new int[] {1280, 375}) {
      page.setViewportSize(width, 800);
      Browsers.assertNoSidewaysScroll(page);
      Browsers.assertAccessible(page);
    }
    page.setViewportSize(1280, 800);
  }
}
