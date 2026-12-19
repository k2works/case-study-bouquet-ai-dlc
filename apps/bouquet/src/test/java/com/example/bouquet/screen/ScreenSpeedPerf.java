package com.example.bouquet.screen;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.PerfReport;
import com.example.bouquet.RunningApp;
import com.example.bouquet.TestPasswords;
import com.example.bouquet.bootstrap.PerfSeed;
import com.example.bouquet.bootstrap.StaffSeed;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.SelectOption;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 画面と操作の速さ。ふだんの検査には入れず、bouquet:perf で動かす（NFR1、NFR2.3）。 */
@DisplayName("画面と操作の速さ")
class ScreenSpeedPerf {

  /** 1 回目は数えないので、20 回を数えるには 21 回動かす。 */
  private static final int ROUNDS = 21;

  private static final double REQUIRED_RATIO = 19.0 / 20;

  @TempDir Path varDir;

  private final PerfReport report = new PerfReport();

  @Test
  @DisplayName("花材 100 種類、受注 1,000 件で、C1 から C4、S1 から S6、確定、在庫の保存、ログインが、20 回中 19 回以上 2 秒以内に見える")
  void showsEveryScreenWithinTwoSeconds() {
    PerfSeed.insert(varDir);
    String password = StaffSeed.register(varDir, "hanako", "架空 花子");
    try (RunningApp app = RunningApp.start(varDir, RunningApp.freePort());
        Browsers browsers = Browsers.open("chrome")) {
      Page customer = browsers.newPage(375);
      Page staff = browsers.newPage(1280);
      for (int round = 0; round < ROUNDS; round++) {
        orderBouquet(app, customer);
        logIn(app, staff, password);
        openStaffScreens(app, staff);
        logOut(staff);
      }
      report.note(
          "ブラウザー：Chrome "
              + customer.evaluate(
                  "navigator.userAgentData.brands.map(b => b.brand + ' ' + b.version).join(', ')"));
    }
    report.note(
        "データ：花材 %d 種類、受注 %d 件（うち 7 日間に %d 件）、在庫の 3 分の 1 は 30 日前の入力"
            .formatted(PerfSeed.MATERIALS, PerfSeed.ORDERS, PerfSeed.ORDERS_IN_SEVEN_DAYS));
    report.write("screens.md", "画面と操作の速さ（NFR1.1、NFR1.2、NFR1.3、NFR2.3）");

    // 画面は C1 から C4 と S1 から S6 の 10、操作はログインの 2 通りと在庫の保存の 3。確定は C4 に含む
    assertThat(report.times()).hasSize(13);
    assertThat(report.times().values()).allMatch(times -> times.size() == ROUNDS - 1);
    assertThat(report.slowerThan(REQUIRED_RATIO)).isEmpty();
  }

  private void orderBouquet(RunningApp app, Page page) {
    report.measureAfterFirst(
        "C1 花束を選ぶ",
        () -> {
          page.navigate(app.url("/"));
          ready(page, "花束を選ぶ", page.getByTestId("bouquet-order").last());
        });
    report.measureAfterFirst(
        "C2 注文の入力",
        () -> {
          page.getByTestId("bouquet-order").first().click();
          ready(page, "注文の内容を入力する", page.getByTestId("order-confirm"));
        });
    page.getByTestId("delivery-date").selectOption(new SelectOption().setIndex(1));
    page.getByTestId("recipient-name").fill("見本 一郎");
    page.getByTestId("recipient-address").fill("架空県見本市 1-2-3");
    page.getByTestId("recipient-phone").fill("000-0000-0000");
    page.getByTestId("customer-name").fill("見本 花子");
    page.getByTestId("customer-phone").fill("000-0000-0001");
    report.measureAfterFirst(
        "C3 内容の確認",
        () -> {
          page.getByTestId("order-confirm").click();
          ready(page, "内容を確認する", page.getByTestId("order-place"));
        });
    report.measureAfterFirst(
        "C4 完了（注文の確定）",
        () -> {
          page.getByTestId("order-place").click();
          ready(page, "ご注文を受け付けました", page.getByTestId("back-to-bouquets"));
        });
  }

  private void logIn(RunningApp app, Page page, String password) {
    report.measureAfterFirst(
        "S1 ログイン",
        () -> {
          page.navigate(app.url("/staff/login"));
          ready(page, "ログイン", page.getByTestId("login-submit"));
        });
    page.getByTestId("login-name").fill("hanako");
    page.getByTestId("login-password").fill(TestPasswords.random(16));
    report.measureAfterFirst(
        "ログイン（合わない）",
        () -> {
          page.getByTestId("login-submit").click();
          page.getByTestId("login-problem").waitFor();
          ready(page, "ログイン", page.getByTestId("login-submit"));
        });
    page.getByTestId("login-password").fill(password);
    report.measureAfterFirst(
        "ログイン（合う。S2 が開くまで）",
        () -> {
          page.getByTestId("login-submit").click();
          ready(page, "受注一覧", page.getByTestId("order-row").last());
        });
  }

  private void openStaffScreens(RunningApp app, Page page) {
    open(app, page, "S2 受注一覧", "/staff/orders", "受注一覧", "order-row");
    open(app, page, "S3 在庫推移", "/staff/projection", "在庫推移", "projection-row");
    open(app, page, "S5 花材", "/staff/materials", "花材", "material-row");
    open(app, page, "S6 花束", "/staff/bouquets", "花束", "bouquet-row");
    open(app, page, "S4 在庫", "/staff/stock", "在庫と入荷予定を入力する", "stock-save");
    report.measureAfterFirst(
        "在庫の保存",
        () -> {
          page.getByTestId("stock-save").click();
          page.getByTestId("notice-success").waitFor();
          ready(page, "在庫と入荷予定を入力する", page.getByTestId("stock-save"));
        });
  }

  private void open(
      RunningApp app, Page page, String operation, String address, String heading, String last) {
    report.measureAfterFirst(
        operation,
        () -> {
          page.navigate(app.url(address));
          ready(page, heading, page.getByTestId(last).last());
        });
  }

  private static void logOut(Page page) {
    page.getByTestId("logout").click();
    page.getByTestId("login-form").waitFor();
  }

  /** 見出しと、いちばん下の中身が見え、操作できるようになるまで待つ。 */
  private static void ready(Page page, String heading, Locator last) {
    page.locator("h1", new Page.LocatorOptions().setHasText(heading)).waitFor();
    last.waitFor();
    assertThat(last.isEnabled()).isTrue();
  }
}
