package com.example.bouquet.gateway;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.screen.Browsers;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.assertions.LocatorAssertions;
import com.microsoft.playwright.options.SelectOption;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** 時間がかかった確定（Q3、NFR11.20、BR26.2）。保存を遅らせる部品は試験のアプリにしかないので、画面の試験だが、試験のアプリの上で動かす。 */
@Tag("u4")
@DisplayName("時間がかかった確定の画面と記録")
class SlowPlacementScreenIT extends EntryTestApp {

  private static final String UNKNOWN = "結果を確かめられませんでした。もう一度「この内容で注文する」を押してください。注文が重なることはありません";

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("保存が 11 秒かかると、画面は 10 秒で待つのをやめて結果が分からないと示し、記録には時間と受注番号の行が残る")
  void showsUnknownAndRecordsSlowPlacement(String channel) {
    String bouquetId =
        registerBouquet("遅れる花束 " + UUID.randomUUID().toString().substring(0, 8), "5");
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = browsers.newPage(1280);
      page.navigate("http://localhost:" + port + "/order?bouquetId=" + bouquetId);
      page.getByTestId("delivery-date").selectOption(new SelectOption().setIndex(1));
      page.getByTestId("recipient-name").fill("届け先の目印");
      page.getByTestId("recipient-address").fill("架空県見本市見本町 1-2-3");
      page.getByTestId("recipient-phone").fill("000-0000-0000");
      page.getByTestId("customer-name").fill("注文者の目印");
      page.getByTestId("customer-phone").fill("000-0000-0001");
      page.getByTestId("order-confirm").click();
      assertThat(page.locator("h1")).hasText("内容を確認する");
      int logLength = log().length();

      whileOrderSavingWaits(
          Duration.ofSeconds(11),
          () -> {
            page.getByTestId("order-place").click();
            assertThat(page.getByTestId("order-unknown"))
                .isVisible(new LocatorAssertions.IsVisibleOptions().setTimeout(12_000));
            assertThat(page.getByTestId("order-unknown")).hasText(UNKNOWN);
            // 遅らせた保存が終わるのを待つ
            page.waitForTimeout(2_000);
            return null;
          });

      assertThat(log().substring(logLength))
          .containsPattern(
              "WARN .*op=placeOrder kind=slow elapsedMillis=1[01]\\d{3} result=placed order=A-\\d{4}");
    }
  }

  @Test
  @DisplayName("全画面用の動きのファイルの待ち時間は、記録の境目（PlacementRecordsTest で確かめる 10,000 ミリ秒）と同じ 10 秒")
  void waitsAsLongAsRecordBoundary() {
    EntryClient client = newClient();

    assertThat(client.get("/assets/app.js").body()).contains("const ANSWER_WAIT_MILLIS = 10000;");
  }
}
