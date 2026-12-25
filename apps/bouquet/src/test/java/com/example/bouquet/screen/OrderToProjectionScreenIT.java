package com.example.bouquet.screen;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.RunningApp;
import com.example.bouquet.bootstrap.StaffSeed;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.SelectOption;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@Tag("u1")
@DisplayName("花材の登録から、注文、S2 受注一覧、S3 在庫推移まで")
class OrderToProjectionScreenIT {

  private static final DateTimeFormatter DATE =
      DateTimeFormatter.ofPattern("M/d（E）", Locale.JAPANESE);

  @TempDir Path varDir;

  private RunningApp app;
  private final List<String> problems = new ArrayList<>();

  @AfterEach
  void stopApp() {
    if (app != null) {
      app.close();
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @Tag("u6")
  @DisplayName(
      "何もない状態から、花材、花束、在庫を登録し、得意先が注文すると、受注が一覧に載り、出荷日からの見込みが減り、日持ちを過ぎる日に残りが廃棄になる（US3.1、US4.4、AC4.4.2）")
  void connectsOrderToProjection(String channel) {
    String password = StaffSeed.register(varDir, "hanako", "架空 花子");
    app = RunningApp.start(varDir, RunningApp.freePort());
    try (Browsers browsers = Browsers.open(channel)) {
      Page staff = logIn(browsers, password);
      assertThat(staff.getByTestId("notice-info")).hasText("今日以降の受注はありません");
      assertUsable(staff, "受注一覧");

      staff.getByTestId("menu-projection").click();
      assertThat(staff.getByTestId("notice-info")).hasText("花材がまだありません");
      assertUsable(staff, "在庫推移");
      // 絞り込みが残ったアドレスで開いても、絞り込みに関係なく、花材がないことを示す（W16 の 6）
      staff.navigate(app.url("/staff/projection?only=problems"));
      assertThat(staff.getByTestId("notice-info")).hasText("花材がまだありません");
      assertThat(staff.getByTestId("projection-none")).hasCount(0);
      staff.getByTestId("go-to-materials").click();
      registerMaterial(staff);
      registerBouquet(staff);

      staff.getByTestId("menu-projection").click();
      assertThat(staff.getByTestId("projection-row")).containsText("在庫が未入力");
      assertUsable(staff, "在庫推移");
      staff.getByTestId("projection-enter-stock").click();
      enterStock(staff);
      staff.getByTestId("go-to-projection").click();
      // 今日入荷した 30 本は、日持ち 5 日なので 5 日後まで使え、6 日後に廃棄になる
      assertThat(figures(staff)).containsExactly("30", "30", "30", "30", "30", "30", "0 廃棄 30");

      LocalDate shippingDate = placeOrder(browsers);

      staff.getByTestId("menu-orders").click();
      assertThat(staff.getByTestId("order-row")).hasCount(1);
      assertThat(staff.getByTestId("order-row")).containsText("A-0001");
      assertThat(staff.getByTestId("order-row")).containsText("見本 一郎");
      assertThat(staff.getByTestId("order-row")).containsText(DATE.format(shippingDate));
      assertUsable(staff, "受注一覧");

      staff.getByTestId("menu-projection").click();
      List<String> expected =
          new ArrayList<>(
              today()
                  .datesUntil(today().plusDays(6))
                  .map(date -> date.isBefore(shippingDate) ? "30" : "25")
                  .toList());
      expected.add("0 廃棄 25");
      assertThat(figures(staff)).isEqualTo(expected);
      assertUsable(staff, "在庫推移");
      // 幅 1,280 では、表の中も横に動かさずに、7 日間をすべて見られる
      assertThat(
              staff
                  .getByTestId("projection-table")
                  .evaluate("frame => frame.scrollWidth <= frame.clientWidth"))
          .isEqualTo(true);
      // 見た目と動きが、安全の設定（CSP）で止められていない
      assertThat(problems).isEmpty();
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @Tag("u6")
  @Tag("u3")
  @DisplayName(
      "架空のデータの受注と在庫推移を、キーボードだけで見て、在庫の入力へ進める。目印のある表も、幅 1,280 で横に動かさずに見られ、確認待ちの目印から在庫の入力へ進める")
  void worksWithKeyboardOnly(String channel) {
    StaffSeed.insertSampleData(varDir);
    String password = StaffSeed.register(varDir, "hanako", "架空 花子");
    app = RunningApp.start(varDir, RunningApp.freePort());
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = logIn(browsers, password);
      assertThat(page.getByTestId("order-count")).hasText("今日以降に出荷する受注：4 件");
      assertThat(page.getByTestId("order-row")).hasCount(4);
      assertUsable(page, "受注一覧");

      page.getByTestId("menu-projection").focus();
      page.keyboard().press("Enter");
      // 架空のデータの花材は 6 種類。U3 で足した、どこにも使わない花材を含む
      assertThat(page.getByTestId("projection-row")).hasCount(6);
      assertThat(page.getByTestId("menu-projection")).hasAttribute("aria-current", "page");
      assertUsable(page, "在庫推移");
      for (String mark :
          List.of(
              "projection-discard",
              "projection-expired",
              "projection-stale",
              "projection-unconfirmed",
              "projection-enter-stock")) {
        assertThat(page.getByTestId(mark).first()).isVisible();
      }
      assertThat(page.getByTestId("projection-row").first()).containsText("不足");
      assertThat(
              page.getByTestId("projection-table")
                  .evaluate("frame => frame.scrollWidth <= frame.clientWidth"))
          .isEqualTo(true);

      page.getByTestId("logout").focus();
      page.keyboard().press("Tab");
      assertThat(Browsers.focused(page)).isEqualTo("projection-stock");
      // U6 で、期間と絞り込みの部品と、内訳を開く花材名のボタンが、表の前と各行の初めに入った
      for (String next : List.of("projection-days-7", "projection-only", "projection-table")) {
        page.keyboard().press("Tab");
        assertThat(Browsers.focused(page)).isEqualTo(next);
      }
      // 不足のカスミソウ、廃棄のバラ（赤）とチューリップの順に並び、チューリップの名前の下に確認待ちがある
      for (String name : List.of("カスミソウ", "バラ（赤）", "チューリップ")) {
        page.keyboard().press("Tab");
        assertThat(Browsers.focused(page)).isEqualTo("projection-material");
        assertThat(page.locator(":focus")).hasText(name);
      }
      page.keyboard().press("Tab");
      assertThat(Browsers.focused(page)).isEqualTo("projection-unconfirmed");
      page.keyboard().press("Enter");
      assertThat(page.locator("h1")).hasText("在庫と入荷予定を入力する");
      assertThat(page.getByTestId("stock-material").locator("option:checked")).hasText("チューリップ");

      page.goBack();
      page.getByTestId("projection-stock").focus();
      page.keyboard().press("Enter");
      assertThat(page.locator("h1")).hasText("在庫と入荷予定を入力する");
      assertThat(problems).isEmpty();
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @Tag("u2")
  @Tag("u6")
  @DisplayName(
      "入荷予定を入れて保存すると、予定の日からの見込みが増える。届いた本数を直して「入荷した」を押すと、予定が消え、今日からの見込みが増える（US4.2、US4.3、AC4.3.1）")
  void connectsArrivalToProjection(String channel) {
    String password = StaffSeed.register(varDir, "hanako", "架空 花子");
    app = RunningApp.start(varDir, RunningApp.freePort());
    try (Browsers browsers = Browsers.open(channel)) {
      Page staff = logIn(browsers, password);
      staff.getByTestId("menu-materials").click();
      registerMaterial(staff);
      staff.getByTestId("menu-projection").click();
      staff.getByTestId("projection-enter-stock").click();
      enterStock(staff);

      staff.getByTestId("arrival-add").click();
      staff.getByTestId("arrival-expected-on").fill(today().plusDays(2).toString());
      staff.getByTestId("arrival-quantity").fill("20");
      staff.getByTestId("arrivals-save").click();
      assertThat(staff.getByTestId("notice-success")).hasText("入荷予定を保存しました");
      staff.getByTestId("go-to-projection").click();
      // 予定のままの 20 本も、予定の日から見込みに足す
      assertThat(figures(staff).subList(0, 4)).containsExactly("30", "30", "50", "50");

      // 2 日早く、15 本だけ届いた。在庫は今日入力したので、もう数えたかを尋ねられる
      staff.getByTestId("projection-stock").click();
      staff.getByTestId("arrival-receive").click();
      staff.getByTestId("receipt-quantity").fill("15");
      staff.getByTestId("receipt-not-counted").check();
      staff.getByTestId("receipt-submit").click();
      assertThat(staff.getByTestId("notice-success")).hasText("15 本を在庫に移しました");
      assertThat(staff.getByTestId("lot-quantity")).hasValue("45");
      assertThat(staff.getByTestId("arrivals-none")).isVisible();
      staff.getByTestId("go-to-projection").click();
      assertThat(figures(staff).subList(0, 4)).containsExactly("45", "45", "45", "45");
      assertThat(problems).isEmpty();
    }
  }

  private Page logIn(Browsers browsers, String password) {
    Page page = newPage(browsers, 1280);
    page.navigate(app.url("/staff/login"));
    page.getByTestId("login-name").fill("hanako");
    page.getByTestId("login-password").fill(password);
    page.getByTestId("login-submit").click();
    page.waitForURL(app.url("/staff/orders"));
    return page;
  }

  private Page newPage(Browsers browsers, int width) {
    Page page = browsers.newPage(width);
    page.onConsoleMessage(message -> {
      if (message.type().equals("error")) {
        problems.add(message.text());
      }
    });
    return page;
  }

  private static void registerMaterial(Page page) {
    page.getByTestId("material-add").click();
    page.getByTestId("material-name").fill("バラ（赤）");
    page.getByTestId("material-shelf-life").fill("5");
    page.getByTestId("material-save").click();
    assertThat(page.getByTestId("notice-success")).hasText("保存しました");
  }

  private static void registerBouquet(Page page) {
    page.getByTestId("menu-bouquets").click();
    page.getByTestId("bouquet-add").click();
    page.getByTestId("bouquet-name").fill("春のバラの花束");
    page.getByTestId("bouquet-price").fill("5500");
    page.getByTestId("recipe-material").selectOption(new SelectOption().setLabel("バラ（赤）"));
    page.getByTestId("recipe-quantity").fill("5");
    page.getByTestId("bouquet-save").click();
    assertThat(page.getByTestId("notice-success")).hasText("保存しました");
  }

  private static void enterStock(Page page) {
    page.getByTestId("lot-arrived-on").fill(today().toString());
    page.getByTestId("lot-quantity").fill("30");
    page.getByTestId("stock-save").click();
    assertThat(page.getByTestId("notice-success")).hasText("現在の在庫を保存しました");
  }

  /** 得意先として、ログインしていない別の画面から注文し、出荷日を返す。 */
  private LocalDate placeOrder(Browsers browsers) {
    Page page = newPage(browsers, 375);
    page.navigate(app.url("/"));
    page.getByTestId("bouquet-order").click();
    page.getByTestId("delivery-date").selectOption(new SelectOption().setIndex(1));
    LocalDate deliveryDate = LocalDate.parse(page.getByTestId("delivery-date").inputValue());
    page.getByTestId("recipient-name").fill("見本 一郎");
    page.getByTestId("recipient-address").fill("架空県見本市見本町 1-2-3");
    page.getByTestId("recipient-phone").fill("000-0000-0000");
    page.getByTestId("customer-name").fill("見本 花子");
    page.getByTestId("customer-phone").fill("000-0000-0001");
    page.getByTestId("order-confirm").click();
    page.getByTestId("order-place").click();
    assertThat(page.getByTestId("order-number")).hasText("A-0001");
    return deliveryDate.minusDays(1);
  }

  /** 花材が 1 つだけのときの、7 日間の見込み。本数の下の「廃棄 10」は、空白 1 つでつなぐ。 */
  private static List<String> figures(Page page) {
    Locator figures = page.getByTestId("projection-figure");
    assertThat(figures).hasCount(7);
    return figures.allInnerTexts().stream()
        .map(text -> text.strip().replaceAll("\\s+", " "))
        .toList();
  }

  private static LocalDate today() {
    return LocalDate.now(ZoneId.of("Asia/Tokyo"));
  }

  private static void assertUsable(Page page, String heading) {
    assertThat(page.locator("h1")).hasText(heading);
    for (int width : new int[] {375, 900, 1280}) {
      page.setViewportSize(width, 800);
      Browsers.assertNoSidewaysScroll(page);
      Browsers.assertAccessible(page);
    }
  }
}
