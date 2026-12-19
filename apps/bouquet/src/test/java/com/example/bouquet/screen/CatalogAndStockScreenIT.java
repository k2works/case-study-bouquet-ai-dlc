package com.example.bouquet.screen;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.RunningApp;
import com.example.bouquet.bootstrap.StaffSeed;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.SelectOption;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@Tag("u1")
@Tag("u2")
@DisplayName("S4 在庫、S5 花材、S6 花束の画面")
class CatalogAndStockScreenIT {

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
  @DisplayName("何もない状態から、花材、花束、在庫を順に登録できる。どの画面も axe の違反がなく、決めた幅で使える")
  void registersFromNothing(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = logIn(browsers);

      page.navigate(app.url("/staff/bouquets"));
      assertThat(page.getByTestId("notice-info")).hasText("先に花材を登録してください");
      assertUsable(page, "花束");
      page.navigate(app.url("/staff/stock"));
      assertUsable(page, "在庫と入荷予定を入力する");
      page.getByTestId("go-to-materials").click();
      assertThat(page.getByTestId("notice-info")).hasText("花材がまだありません。最初の花材を足してください");
      assertUsable(page, "花材");

      page.getByTestId("material-add").click();
      assertThat(Browsers.focused(page)).isEqualTo("material-name");
      assertUsable(page, "花材");
      page.getByTestId("material-save").click();
      assertThat(page.getByTestId("error-list").getByRole(AriaRole.LINK)).hasCount(2);
      assertThat(Browsers.focused(page)).isEqualTo("error-list");
      assertUsable(page, "花材");
      addMaterial(page, "バラ（赤）", "5");
      addMaterial(page, "とても長い名前の花材".repeat(5), "7");
      assertUsable(page, "花材");

      page.getByTestId("menu-bouquets").click();
      page.getByTestId("bouquet-add").click();
      assertUsable(page, "花束");
      page.getByTestId("bouquet-save").click();
      assertUsable(page, "花束");
      page.getByTestId("bouquet-name").fill("春のバラの花束");
      page.getByTestId("bouquet-price").fill("5500");
      page.getByTestId("recipe-material").selectOption(label("バラ（赤）"));
      page.getByTestId("recipe-quantity").fill("5");
      page.getByTestId("bouquet-save").click();
      assertThat(page.getByTestId("notice-success")).hasText("保存しました");
      assertThat(page.getByTestId("bouquet-row")).containsText("バラ（赤） 5 本");
      assertUsable(page, "花束");

      page.getByTestId("menu-materials").click();
      page.getByTestId("material-stock").first().click();
      assertThat(page.getByTestId("stock-material").locator("option:checked")).hasText("バラ（赤）");
      assertUsable(page, "在庫と入荷予定を入力する");
      page.getByTestId("stock-save").click();
      assertThat(page.getByTestId("error-list")).containsText("1 行目：入荷日を選んでください");
      assertUsable(page, "在庫と入荷予定を入力する");

      // 見た目と動きが、安全の設定（CSP）で止められていない
      assertThat(problems).isEmpty();
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("キーボードだけで、花材を登録し、在庫の行を足し、除き、保存できる。操作の場所は、足した行と次の行に移る")
  void worksWithKeyboardOnly(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = logIn(browsers);
      page.navigate(app.url("/staff/materials?add"));
      page.keyboard().type("バラ（赤）");
      page.keyboard().press("Tab");
      page.keyboard().type("5");
      page.keyboard().press("Enter");
      assertThat(page.getByTestId("notice-success")).hasText("保存しました");

      page.getByTestId("material-stock").focus();
      page.keyboard().press("Enter");
      assertThat(page.locator("h1")).hasText("在庫と入荷予定を入力する");
      page.getByTestId("lot-add").focus();
      page.keyboard().press("Enter");
      assertFocusIsInRow(page, 1, "lot-arrived-on");
      page.getByTestId("lot-add").focus();
      page.keyboard().press("Space");
      assertThat(rowNumbers(page)).containsExactly("1 行目", "2 行目", "3 行目");
      assertFocusIsInRow(page, 2, "lot-arrived-on");

      // 1 行目を除くと次の行へ、最後の行を除くと「足す」のボタンへ移る
      page.getByTestId("lot-remove").nth(0).focus();
      page.keyboard().press("Enter");
      assertThat(rowNumbers(page)).containsExactly("1 行目", "2 行目");
      assertFocusIsInRow(page, 0, "lot-arrived-on");
      page.getByTestId("lot-remove").nth(1).focus();
      page.keyboard().press("Enter");
      assertThat(Browsers.focused(page)).isEqualTo("lot-add");

      page.getByTestId("lot-arrived-on").fill(today().toString());
      page.getByTestId("lot-quantity").focus();
      page.keyboard().type("20");
      page.keyboard().press("Enter");
      assertThat(page.getByTestId("notice-success")).hasText("現在の在庫を保存しました");
      assertThat(page.getByTestId("lot-quantity")).hasValue("20");
      assertThat(problems).isEmpty();
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("足した行も、誤りのあとも送られる。花材を選ぶと下の内容が変わり、「入力を元に戻す」と「やめる」で保存した内容に戻る")
  void sendsAddedRowsAndRestores(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = logIn(browsers);
      addMaterial(page, "バラ（赤）", "5");
      addMaterial(page, "カスミソウ", "7");

      page.navigate(app.url("/staff/bouquets?add"));
      page.getByTestId("bouquet-name").fill("春のバラの花束");
      page.getByTestId("bouquet-price").fill("5500");
      fillRecipe(page, 0, "バラ（赤）", "5");
      page.getByTestId("recipe-add").click();
      assertFocusIsInRow(page, 1, "recipe-material");
      page.getByTestId("bouquet-save").click();
      assertThat(page.getByTestId("error-list")).containsText("構成の 2 行目：花材を選んでください");
      fillRecipe(page, 1, "カスミソウ", "3");
      page.getByTestId("bouquet-hidden").check();
      page.getByTestId("bouquet-save").click();
      assertThat(page.getByTestId("bouquet-row")).containsText("バラ（赤） 5 本、カスミソウ 3 本");
      assertThat(page.getByTestId("bouquet-row")).containsText("出さない");
      page.getByTestId("bouquet-add").click();
      page.getByTestId("bouquet-cancel").click();
      assertThat(page.getByTestId("bouquet-save")).hasCount(0);

      page.navigate(app.url("/staff/stock"));
      page.getByTestId("stock-material").selectOption(label("カスミソウ"));
      page.waitForURL(url -> url.contains("materialId="));
      assertThat(page.getByTestId("stock-material").locator("option:checked")).hasText("カスミソウ");
      assertThat(page.getByTestId("stock-not-entered")).hasText("在庫をまだ入力していません");
      fillLot(page, 0, today(), "20");
      page.getByTestId("lot-add").click();
      fillLot(page, 1, today().minusDays(1), "40");
      page.getByTestId("stock-save").click();
      assertThat(page.getByTestId("notice-success")).hasText("現在の在庫を保存しました");
      assertThat(page.getByTestId("lot-quantity").nth(0)).hasValue("40");
      assertThat(page.getByTestId("lot-quantity").nth(1)).hasValue("20");

      page.getByTestId("lot-remove").nth(0).click();
      page.getByTestId("stock-reset").click();
      assertThat(page.getByTestId("lot-quantity")).hasCount(2);
      assertThat(problems).isEmpty();
    }
  }

  private Page logIn(Browsers browsers) {
    String password = StaffSeed.register(varDir, "hanako", "架空 花子");
    app = RunningApp.start(varDir, RunningApp.freePort());
    Page page = browsers.newPage(1280);
    page.onConsoleMessage(message -> {
      if (message.type().equals("error")) {
        problems.add(message.text());
      }
    });
    page.navigate(app.url("/staff/login"));
    page.getByTestId("login-name").fill("hanako");
    page.getByTestId("login-password").fill(password);
    page.getByTestId("login-submit").click();
    page.waitForURL(app.url("/staff/orders"));
    return page;
  }

  private void addMaterial(Page page, String name, String shelfLifeDays) {
    page.navigate(app.url("/staff/materials?add"));
    page.getByTestId("material-name").fill(name);
    page.getByTestId("material-shelf-life").fill(shelfLifeDays);
    page.getByTestId("material-save").click();
    assertThat(page.getByTestId("notice-success")).hasText("保存しました");
    assertThat(page.getByTestId("material-row").last()).containsText(name);
  }

  private static void fillRecipe(Page page, int row, String material, String quantity) {
    page.getByTestId("recipe-material").nth(row).selectOption(label(material));
    page.getByTestId("recipe-quantity").nth(row).fill(quantity);
  }

  private static void fillLot(Page page, int row, LocalDate arrivedOn, String quantity) {
    page.getByTestId("lot-arrived-on").nth(row).fill(arrivedOn.toString());
    page.getByTestId("lot-quantity").nth(row).fill(quantity);
  }

  private static SelectOption label(String text) {
    return new SelectOption().setLabel(text);
  }

  private static void assertFocusIsInRow(Page page, int row, String testId) {
    Locator field = page.getByTestId(testId).nth(row);
    assertThat(field.evaluate("field => field === document.activeElement")).isEqualTo(true);
  }

  private static List<String> rowNumbers(Page page) {
    return page.getByTestId("row-number").allInnerTexts();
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
