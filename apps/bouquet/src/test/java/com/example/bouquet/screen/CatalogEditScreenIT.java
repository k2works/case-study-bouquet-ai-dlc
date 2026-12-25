package com.example.bouquet.screen;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.RunningApp;
import com.example.bouquet.TestPhotos;
import com.example.bouquet.bootstrap.StaffSeed;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Route;
import com.microsoft.playwright.options.FilePayload;
import com.microsoft.playwright.options.SelectOption;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@Tag("u3")
@DisplayName("S5 と S6 の直す、消す、写真の画面と、C1 の写真（W21 から W27）")
class CatalogEditScreenIT {

  private static final String DESCRIPTION = "赤いバラ 5 本の花束";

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
  @DisplayName("写真を選ぶと、預けた写真を小さく示す。使えない写真は理由を示し、取り消せる。写真付きで保存すると C1 に出る")
  void choosesPhoto(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = logIn(browsers);
      registerMaterial(page);
      page.navigate(app.url("/staff/bouquets?add"));
      assertThat(page.getByTestId("photo-input")).isVisible();
      assertThat(page.getByTestId("photo-description")).isHidden();
      fillBouquet(page);

      // 名前だけが写真らしいファイルは、受け取る側が形式で断る
      choose(page, file("見本の花.jpg", "image/jpeg", "%PDF-1.7".getBytes(StandardCharsets.US_ASCII)));
      assertThat(page.getByTestId("photo-error"))
          .hasText("「見本の花.jpg」は写真として使えません。JPEG、PNG、WebP のどれかを選んでください。5 MB までの写真を選べます");
      assertThat(Browsers.focused(page)).isEqualTo("photo-error");
      assertThat(page.getByTestId("photo-cancel")).isVisible();
      assertUsable(page, "花束");

      // 画面で読めなかった写真は、印を付けて送り、読み込めない写真として預かる
      choose(page, file("こわれた花.jpg", "image/jpeg", broken()));
      assertThat(page.getByTestId("photo-error"))
          .hasText("この写真は読み込めません。別の写真を選んでください。JPEG、PNG、WebP のどれかで、5 MB までの写真を選べます");
      page.getByTestId("photo-cancel").click();
      assertThat(page.getByTestId("photo-error")).hasCount(0);
      assertThat(page.getByTestId("photo-cancel")).isHidden();
      assertThat(page.getByTestId("photo-description")).isHidden();

      choose(page, file("赤いバラ.jpg", "image/jpeg", jpeg(640, 480)));
      Locator pending = page.getByTestId("photo-pending").locator("img");
      assertThat(pending)
          .hasAttribute("src", Pattern.compile("^/staff/bouquets/photos/[0-9a-f]{32}$"));
      // 写真を読み終えるまで待ってから、大きさを比べる（1 回だけ読むと、読み終える前に比べることがある）
      assertThat(pending).hasJSProperty("complete", true);
      assertThat(pending).hasJSProperty("naturalWidth", 640);
      assertThat(page.getByTestId("photo-status")).hasText("写真を預かりました。保存すると、花束に付きます");
      assertThat(page.getByTestId("photo-description")).isVisible();
      assertUsable(page, "花束");

      // 説明がなければ保存しない。預かった写真は残る
      page.getByTestId("bouquet-save").click();
      assertThat(page.getByTestId("error-list")).containsText("写真の説明を入力してください");
      assertThat(page.getByTestId("photo-pending")).isVisible();
      page.getByTestId("photo-description").fill(DESCRIPTION);
      page.getByTestId("bouquet-save").click();
      assertThat(page.getByTestId("notice-success")).hasText("保存しました");

      page.navigate(app.url("/"));
      Locator photo = page.getByTestId("bouquet-photo");
      assertThat(photo).hasAttribute("alt", DESCRIPTION);
      assertThat(photo).hasAttribute("loading", "lazy");
      photo.scrollIntoViewIfNeeded();
      page.waitForFunction(
          "() => document.querySelector('[data-testid=\"bouquet-photo\"]').naturalWidth > 0");
      assertThat(page.content()).doesNotContain("blob:", "data:image");
      for (int width : new int[] {375, 1280}) {
        page.setViewportSize(width, 800);
        Browsers.assertNoSidewaysScroll(page);
        Browsers.assertAccessible(page);
      }
      assertThat(problems).isEmpty();
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("写真を預ける途中で故障したら、写真の欄に問い合わせの番号を示す。答えが届かなければ、番号なしで選び直すように示す（NFR11.13）")
  void showsInquiryWhenPhotoFails(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = logIn(browsers);
      registerMaterial(page);
      page.navigate(app.url("/staff/bouquets?add"));
      fillBouquet(page);

      page.route(
          "**/staff/bouquets/photos",
          route ->
              route.fulfill(
                  new Route.FulfillOptions()
                      .setStatus(500)
                      .setContentType("text/html; charset=utf-8")
                      .setBody(
                          "<main data-testid=\"staff-error\"><h1>表示できませんでした</h1>"
                              + "<p class=\"small\" data-inquiry-number>問い合わせの番号：ab12cd34</p>"
                              + "</main>")));
      choose(page, file("赤いバラ.jpg", "image/jpeg", jpeg(640, 480)));
      assertThat(page.getByTestId("photo-error"))
          .hasText("写真を受け取れませんでした。もう一度選んでください。問い合わせの番号：ab12cd34");
      assertThat(page.locator("[data-pending-id]")).hasValue("");

      page.unroute("**/staff/bouquets/photos");
      page.route("**/staff/bouquets/photos", Route::abort);
      choose(page, file("赤いバラ.jpg", "image/jpeg", jpeg(640, 480)));
      assertThat(page.getByTestId("photo-error")).hasText("写真を受け取れませんでした。もう一度選んでください");
      page.unroute("**/staff/bouquets/photos");
      assertUsable(page, "花束");
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("「写真を除く」と写真を選ぶことは、後の操作が勝つ。取り消すと、登録済みの写真に戻る")
  void laterPhotoChangeWins(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = logIn(browsers);
      registerMaterial(page);
      registerBouquetWithPhoto(page);
      page.getByTestId("bouquet-edit").click();
      assertThat(page.getByTestId("photo-current")).isVisible();
      assertThat(page.getByTestId("photo-description")).hasValue(DESCRIPTION);
      assertUsable(page, "花束");

      page.getByTestId("photo-remove").click();
      assertThat(page.getByTestId("photo-removed")).hasText("保存すると、写真と説明を除きます");
      assertThat(page.getByTestId("photo-current")).isHidden();
      assertThat(page.getByTestId("photo-description")).isHidden();

      choose(page, file("黄色いバラ.png", "image/png", png(320, 240)));
      assertThat(page.getByTestId("photo-pending")).isVisible();
      assertThat(page.getByTestId("photo-removed")).isHidden();
      assertThat(page.locator("[data-photo-change]")).hasValue("replace");

      page.getByTestId("photo-cancel").click();
      assertThat(page.getByTestId("photo-current")).isVisible();
      assertThat(page.getByTestId("photo-pending")).hasCount(0);
      assertThat(page.locator("[data-photo-change]")).hasValue("keep");

      page.getByTestId("photo-remove").click();
      page.getByTestId("bouquet-save").click();
      assertThat(page.getByTestId("notice-success")).hasText("保存しました");
      page.navigate(app.url("/"));
      assertThat(page.getByTestId("bouquet-no-photo")).hasText("写真はありません");
      assertThat(problems).isEmpty();
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("確認の窓の中だけを Tab が回り、Esc で閉じて「消す」に戻る。「はい、消す」で消える")
  void confirmsRemoval(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = logIn(browsers);
      registerMaterial(page);
      page.getByTestId("material-edit").click();
      assertThat(page.locator("h2#form-heading")).hasText("花材を直す");
      assertUsable(page, "花材");

      page.getByTestId("material-remove").click();
      Locator dialog = page.getByTestId("remove-dialog");
      assertThat(dialog).isVisible();
      assertThat(dialog.evaluate("dialog => dialog.matches(':modal')")).isEqualTo(true);
      assertThat(Browsers.focused(page)).isEqualTo("remove-back");
      Browsers.assertAccessible(page);
      List<String> visited = new ArrayList<>();
      for (int press = 0; press < 4; press++) {
        page.keyboard().press("Tab");
        visited.add(Browsers.focused(page));
      }
      assertThat(visited)
          .containsExactly("remove-proceed", "remove-back", "remove-proceed", "remove-back");
      page.keyboard().press("Escape");
      assertThat(dialog).isHidden();
      // 閉じた知らせは後から届くので、操作の場所が移るのを待つ
      page.waitForFunction("() => document.activeElement?.dataset.testid === 'material-remove'");

      page.getByTestId("material-remove").click();
      page.getByTestId("remove-proceed").click();
      assertThat(page.getByTestId("notice-success")).hasText("「バラ（赤）」を消しました");
      assertThat(page.getByTestId("material-row")).hasCount(0);
      assertThat(problems).isEmpty();
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("保存していない入力や写真があれば、ほかの画面へ移る前に確かめる。保存するときは確かめない")
  void confirmsUnsavedInput(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = logIn(browsers);
      registerMaterial(page);
      page.getByTestId("material-edit").click();
      page.getByTestId("menu-bouquets").click();
      assertThat(page.locator("h1")).hasText("花束");

      page.getByTestId("menu-materials").click();
      page.getByTestId("material-edit").click();
      page.getByTestId("material-shelf-life").fill("6");
      page.getByTestId("menu-bouquets").click();
      Locator unsaved = page.locator("#unsaved-dialog");
      assertThat(unsaved).isVisible();
      Browsers.assertAccessible(page);
      unsaved.getByTestId("dialog-back").click();
      assertThat(page.getByTestId("material-shelf-life")).hasValue("6");
      page.getByTestId("material-save").click();
      assertThat(page.getByTestId("notice-success")).hasText("保存しました");
      assertThat(page.getByTestId("material-row")).containsText("6 日");

      page.navigate(app.url("/staff/bouquets?add"));
      choose(page, file("赤いバラ.jpg", "image/jpeg", jpeg(64, 48)));
      assertThat(page.getByTestId("photo-pending")).isVisible();
      page.getByTestId("menu-materials").click();
      assertThat(page.locator("#unsaved-dialog")).isVisible();
      page.locator("#unsaved-dialog").getByTestId("dialog-proceed").click();
      assertThat(page.locator("h1")).hasText("花材");
      assertThat(problems).isEmpty();
    }
  }

  @Test
  @DisplayName("スクリプトが動かないとき、写真の欄に案内を示し、写真のない花束は登録できる")
  void worksWithoutScripts() {
    try (Browsers browsers = Browsers.open("chrome")) {
      String password = StaffSeed.register(varDir, "hanako", "架空 花子");
      app = RunningApp.start(varDir, RunningApp.freePort());
      Page page = browsers.newPageWithoutScripts(1280);
      page.navigate(app.url("/staff/login"));
      page.getByTestId("login-name").fill("hanako");
      page.getByTestId("login-password").fill(password);
      page.getByTestId("login-submit").click();
      page.waitForURL(app.url("/staff/orders"));
      page.navigate(app.url("/staff/materials"));
      registerMaterial(page);

      page.navigate(app.url("/staff/bouquets?add"));
      assertThat(page.getByTestId("photo-no-script")).hasText("写真を付けるには、ブラウザーのスクリプトを有効にしてください");
      // axe はスクリプトで動くので、ここでは使えない。同じ部品は、ほかの試験で確かめる
      assertThat(page.getByTestId("photo-input")).isHidden();
      fillBouquet(page);
      page.getByTestId("bouquet-save").click();
      assertThat(page.getByTestId("notice-success")).hasText("保存しました");

      page.getByTestId("bouquet-edit").click();
      page.getByTestId("bouquet-remove").click();
      assertThat(page.getByTestId("remove-dialog")).isVisible();
      page.getByTestId("remove-proceed").click();
      assertThat(page.getByTestId("notice-success")).hasText("「春のバラの花束」を消しました");
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("通しの流れ：写真付きの花束を登録し、C1 に写真が出る。「出さない」にすると C1 と得意先用のアドレスから消え、受注には残る")
  void hidesBouquetButKeepsOrder(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = logIn(browsers);
      registerMaterial(page);
      page.getByTestId("material-stock").click();
      page.getByTestId("lot-arrived-on").fill(today().toString());
      page.getByTestId("lot-quantity").fill("30");
      page.getByTestId("stock-save").click();
      assertThat(page.getByTestId("notice-success")).hasText("現在の在庫を保存しました");
      registerBouquetWithPhoto(page);

      Page customer = browsers.newPage(375);
      customer.navigate(app.url("/"));
      String photoAddress = customer.getByTestId("bouquet-photo").getAttribute("src");
      assertThat(customer.request().get(app.url(photoAddress)).status()).isEqualTo(200);
      placeOrder(customer);

      page.getByTestId("menu-bouquets").click();
      page.getByTestId("bouquet-edit").click();
      page.getByTestId("bouquet-hidden").check();
      page.getByTestId("bouquet-save").click();
      assertThat(page.getByTestId("bouquet-row")).containsText("出さない");

      customer.navigate(app.url("/"));
      assertThat(customer.getByTestId("bouquet-card")).hasCount(0);
      assertThat(customer.request().get(app.url(photoAddress)).status()).isEqualTo(404);
      page.navigate(app.url("/staff/orders"));
      assertThat(page.getByTestId("order-row")).containsText("春のバラの花束");

      // 受注のある花束は消せない
      page.navigate(app.url("/staff/bouquets"));
      page.getByTestId("bouquet-edit").click();
      page.getByTestId("bouquet-remove").click();
      assertThat(page.getByTestId("bouquet-blocked"))
          .hasText("春のバラの花束は、受注があるため消せません。商品一覧に「出さない」にできます");
      assertThat(page.getByTestId("remove-dialog")).hasCount(0);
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
    page.navigate(app.url("/staff/materials"));
    return page;
  }

  private static void registerMaterial(Page page) {
    page.getByTestId("material-add").click();
    page.getByTestId("material-name").fill("バラ（赤）");
    page.getByTestId("material-shelf-life").fill("5");
    page.getByTestId("material-save").click();
    assertThat(page.getByTestId("notice-success")).hasText("保存しました");
  }

  private static void fillBouquet(Page page) {
    page.getByTestId("bouquet-name").fill("春のバラの花束");
    page.getByTestId("bouquet-price").fill("5500");
    page.getByTestId("recipe-material").selectOption(new SelectOption().setLabel("バラ（赤）"));
    page.getByTestId("recipe-quantity").fill("5");
  }

  private void registerBouquetWithPhoto(Page page) {
    page.navigate(app.url("/staff/bouquets?add"));
    fillBouquet(page);
    choose(page, file("赤いバラ.jpg", "image/jpeg", jpeg(640, 480)));
    assertThat(page.getByTestId("photo-pending")).isVisible();
    page.getByTestId("photo-description").fill(DESCRIPTION);
    page.getByTestId("bouquet-save").click();
    assertThat(page.getByTestId("notice-success")).hasText("保存しました");
  }

  private static void placeOrder(Page page) {
    page.getByTestId("bouquet-order").click();
    page.getByTestId("delivery-date").selectOption(new SelectOption().setIndex(1));
    page.getByTestId("recipient-name").fill("見本 一郎");
    page.getByTestId("recipient-address").fill("架空県見本市見本町 1-2-3");
    page.getByTestId("recipient-phone").fill("000-0000-0000");
    page.getByTestId("customer-name").fill("見本 花子");
    page.getByTestId("customer-phone").fill("000-0000-0001");
    page.getByTestId("order-confirm").click();
    page.getByTestId("order-place").click();
    assertThat(page.getByTestId("order-number")).hasText("A-0001");
  }

  /** 写真を選び、預けた答えが写真の欄に入るのを待つ。 */
  private static void choose(Page page, FilePayload file) {
    page.getByTestId("photo-input").setInputFiles(file);
    assertThat(page.getByTestId("photo-status")).not().hasText("写真を確かめています…");
    assertThat(page.getByTestId("photo-input")).isEnabled();
  }

  private static FilePayload file(String name, String type, byte[] content) {
    return new FilePayload(name, type, content);
  }

  private static byte[] jpeg(int width, int height) {
    return TestPhotos.jpeg(width, height);
  }

  private static byte[] png(int width, int height) {
    return TestPhotos.png(width, height);
  }

  /** JPEG の頭のあとが途中で切れて、ブラウザーでも読めないファイル。 */
  private static byte[] broken() {
    return TestPhotos.cut(jpeg(640, 480), 40);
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
    page.setViewportSize(1280, 800);
  }
}
