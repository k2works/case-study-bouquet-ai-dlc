package com.example.bouquet.screen;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.PerfReport;
import com.example.bouquet.RunningApp;
import com.example.bouquet.bootstrap.PerfSeed;
import com.example.bouquet.bootstrap.StaffSeed;
import com.microsoft.playwright.Page;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 過去の受注が 5,000 件を超えても、S2 の「過去」を開ける（U5 の
 * SC15、NFR2.18）。データがほかの測りに混ざらないよう、自分の試験用のフォルダーと起動で測る。ふだんの検査には入れず、 bouquet:perf で動かす。
 */
@DisplayName("過去の受注 5,000 件の S2 の速さ")
class PastOrdersSpeedPerf {

  /** 1 回目は数えないので、20 回を数えるには 21 回動かす。 */
  private static final int ROUNDS = 21;

  private static final double REQUIRED_RATIO = 19.0 / 20;
  private static final int PAST_ORDERS = 5_000;
  private static final String FIRST = "過去の 1 ページ目";
  private static final String LAST = "過去の最後のページ";

  @TempDir Path varDir;

  private final PerfReport report = new PerfReport();

  @Test
  @DisplayName("PerfSeed に過去の短い受注 5,000 件を足しても、過去の 1 ページ目と最後のページが、20 回中 19 回以上 2 秒以内に見える（NFR2.18）")
  void showsPastOrdersWithinTwoSeconds() {
    PerfSeed.insert(varDir);
    PerfSeed.insertPastOrders(varDir, PAST_ORDERS);
    String password = StaffSeed.register(varDir, "hanako", "架空 花子");
    String range;
    try (RunningApp app = RunningApp.start(varDir, RunningApp.freePort());
        Browsers browsers = Browsers.open("chrome")) {
      Page page = browsers.newPage(1280);
      page.navigate(app.url("/staff/login"));
      page.getByTestId("login-name").fill("hanako");
      page.getByTestId("login-password").fill(password);
      page.getByTestId("login-submit").click();
      page.waitForURL(app.url("/staff/orders"));
      for (int round = 0; round < ROUNDS; round++) {
        open(page, FIRST, app.url("/staff/orders?scope=past"));
        // 最後より大きいページは、最後のページになる（BR29.5）
        open(page, LAST, app.url("/staff/orders?scope=past&page=999999999"));
      }
      range = page.getByTestId("order-page-range").first().innerText();
    }
    report.note(
        "データ：PerfSeed（受注 %d 件、うち過去 200 件）に、過去の短い受注 %d 件を足す。出荷日は昨日から 365 日前まで"
            .formatted(PerfSeed.ORDERS, PAST_ORDERS));
    report.note("最後のページの範囲の文：" + range);
    report.write("past-orders.md", "過去の受注 5,000 件の S2 の速さ（SC15、NFR2.18）");

    assertThat(range).containsPattern("^5,?151 から 5,?200 件 / 全 5,?200 件$");
    assertThat(report.times()).hasSize(2);
    assertThat(report.slowerThan(REQUIRED_RATIO)).isEmpty();
  }

  private void open(Page page, String operation, String address) {
    report.measureAfterFirst(
        operation,
        () -> {
          page.navigate(address);
          assertThat(page.getByTestId("order-row").first()).isVisible();
        });
  }
}
