package bouquet.staffweb;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import bouquet.catalog.Catalog;
import bouquet.catalog.PhotoFile;
import bouquet.catalog.PhotoInput;
import bouquet.catalog.ProductInput;
import bouquet.catalog.SupplierInput;
import bouquet.shared.Actor;
import bouquet.testing.Pictures;
import bouquet.testing.Staff;
import com.deque.html.axecore.playwright.AxeBuilder;
import com.microsoft.playwright.Request;
import com.microsoft.playwright.options.FilePayload;
import com.microsoft.playwright.options.LoadState;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedClass;
import org.junit.jupiter.params.provider.EnumSource;

@Tag("u2")
@DisplayName("確かめの小窓と、足した画面の使いやすさ（NFR1.9、NFR11.3、NFR11.4、NFR12.3）")
@ParameterizedClass(name = "{0}")
@EnumSource(ScreenTest.Engine.class)
class DialogScreenTest extends ScreenTest {
  private static final List<String> ADDED_SCREENS =
      List.of(
          "/basic-info/products?stopped=true",
          "/basic-info/products/HT001/edit",
          "/basic-info/products/HT001/stop",
          "/basic-info/items?stopped=true",
          "/basic-info/items/BA001/edit",
          "/basic-info/items/BA001/stop",
          "/basic-info/items/BA002/delete",
          "/basic-info/suppliers?stopped=true",
          "/basic-info/shop-contact",
          "/staff-members",
          "/staff-members/new",
          "/staff-members/sato/edit",
          "/staff-members/sato/stop",
          "/staff-members/sato/temporary-password",
          "/operation-log",
          "/operation-log?from=2026-04-02&to=2026-04-01");

  private static void addEverything() {
    var supplier = addSupplier("花の市場");
    addItem("BA001", "バラ 赤", supplier, 3);
    addItem("BA002", "バラ 白", supplier, 3);
    addProduct("HT001", "とても長い名称の、春と夏と秋と冬に使える、大きなブーケ");
  }

  private static void addProduct(String code, String name) {
    addProduct(code, name, Pictures.jpeg(Pictures.fourColors(800, 400)));
  }

  private static void addProduct(String code, String name, byte[] jpeg) {
    var lines = List.of(new ProductInput.Line("BA001", 4));
    var photo = new PhotoInput("", false, new PhotoFile(jpeg));
    app.get(Catalog.class)
        .registerProduct(SATO, code, new ProductInput(name, "", 3300, lines, photo))
        .value();
  }

  /** 担当者は消さないため、ブラウザごとに別の担当者 ID を使う。 */
  private String staffIdOf(String purpose) {
    return purpose + (engine == Engine.WEBKIT ? "-webkit" : "-chromium");
  }

  private void moveToAndPress(String testId, String key) {
    moveTo(testId);
    press(key);
  }

  private void assertAccessible(String state) {
    var violations =
        new AxeBuilder(page)
            .withTags(List.of("wcag2a", "wcag2aa", "wcag21a", "wcag21aa", "best-practice"))
            .analyze()
            .getViolations();
    assertThat(violations)
        .as(state)
        .extracting(rule -> rule.getId() + ": " + rule.getNodes().getFirst().getHtml())
        .isEmpty();
  }

  @Test
  @DisplayName("小窓は「やめる」に位置を置き、Esc で閉じ、外側では閉じず、押したボタンに戻す（NFR11.4）")
  void controlsDialogWithKeyboard() {
    addEverything();
    logIn();
    page.navigate("/basic-info/items/BA001/edit");
    at("name").fill("まだ保存していない名称");
    at("stop").focus();
    page.keyboard().press("Enter");

    var dialog = page.locator("dialog[open]");
    assertThat(dialog).isVisible();
    assertThat(at("cancel")).isFocused();
    assertThat((Boolean) dialog.evaluate("one => one.matches(':modal')")).isTrue();
    assertThat(dialog).hasAccessibleName("BA001 を停止しますか");
    assertThat(dialog).hasAccessibleDescription(Pattern.compile("在庫 0本"));
    for (var i = 0; i < 5; i++) {
      page.keyboard().press(tabKey());
      assertThat(
              (Boolean)
                  page.evaluate(
                      "document.activeElement === document.body"
                          + " || !!document.activeElement.closest('dialog')"))
          .isTrue();
    }
    page.mouse().click(5, 5);
    assertThat(dialog).isVisible();

    page.keyboard().press("Escape");
    assertThat(dialog).hasCount(0);
    assertThat(at("stop")).isFocused();
    assertThat(at("name")).hasValue("まだ保存していない名称");

    page.keyboard().press("Enter");
    assertThat(at("cancel")).isFocused();
    page.keyboard().press("Enter");
    assertThat(dialog).hasCount(0);
    assertThat(at("stop")).isFocused();
    assertThat(app.get(Catalog.class).findItem("BA001").orElseThrow().isActive()).isTrue();
  }

  @Test
  @DisplayName("写真、停止、解除、削除、店の連絡先を、キーボードだけで終えられる（NFR11.4）")
  void managesBasicInfoWithKeyboardOnly() {
    addEverything();
    logIn();
    moveToAndPress("edit-HT001", "Enter");
    page.waitForURL("**/products/HT001/edit**");
    moveTo("photo");
    page.waitForFileChooser(() -> press("Space"))
        .setFiles(
            new FilePayload("花.jpg", "image/jpeg", Pictures.jpeg(Pictures.fourColors(400, 200))));
    assertThat(at("photo-preview")).isVisible();
    moveTo("photoDescription");
    type("赤いバラの花束");
    moveToAndPress("save", "Enter");
    assertThat(at("notice")).containsText("商品 HT001 を変更しました。");

    moveTo("tab-products");
    press("ArrowRight");
    press("Enter");
    page.waitForURL("**/basic-info/items**");
    moveToAndPress("edit-BA001", "Enter");
    page.waitForURL("**/items/BA001/edit**");
    moveToAndPress("stop", "Enter");
    assertThat(at("cancel")).isFocused();
    moveToAndPress("confirm", "Enter");
    assertThat(at("notice")).containsText("単品 BA001 を停止しました。");

    moveToAndPress("includes-stopped", "Space");
    assertThat(at("row-BA001")).containsText("停止中");
    moveToAndPress("edit-BA001", "Enter");
    page.waitForURL("**/items/BA001/edit**");
    moveToAndPress("resume", "Enter");
    assertThat(at("notice")).containsText("単品 BA001 の停止を解除しました。");

    moveToAndPress("edit-BA002", "Enter");
    page.waitForURL("**/items/BA002/edit**");
    moveToAndPress("delete", "Enter");
    assertThat(at("cancel")).isFocused();
    moveToAndPress("confirm", "Enter");
    assertThat(at("notice")).containsText("単品 BA002 を削除しました。");

    moveTo("tab-items");
    press("ArrowRight");
    press("ArrowRight");
    // U3 が、仕入先と店の連絡先の間に「手元の在庫」の切り替えを足した。
    press("ArrowRight");
    press("Enter");
    page.waitForURL("**/basic-info/shop-contact**");
    moveTo("phoneNumber");
    type("03-1234-5678");
    moveTo("receptionHours");
    type("9:00 から 17:00");
    press("Enter");
    assertThat(at("notice")).isVisible();
    assertThat(at("phoneNumber")).hasValue("03-1234-5678");
  }

  @Test
  @DisplayName("担当者の登録と停止、仮のパスワードを見ること、記録を探すことを、キーボードだけで終えられる（NFR11.4）")
  void managesStaffWithKeyboardOnly() {
    var worker = staffIdOf("worker");
    // 選択肢を初めの文字で選ぶため、ブラウザごとに違う文字で始める。
    var firstLetter = engine == Engine.WEBKIT ? "W" : "K";
    Staff.createWithPassword(app, worker, firstLetter + " 鈴木", false);
    var catalog = app.get(Catalog.class);
    var supplier = new SupplierInput("花の市場", "03-1111-1111");
    catalog.registerSupplier(Actor.staff(worker, false), catalog.newSupplierId(), supplier).value();
    var added = staffIdOf("key");
    logIn();
    page.navigate("/staff-members");
    moveToAndPress("add", "Enter");
    page.waitForURL("**/staff-members/new");
    moveTo("staffId");
    type(added);
    moveTo("name");
    type("田中");
    moveToAndPress("save", "Enter");
    assertThat(at("issued-staff-id")).hasText(added);
    moveToAndPress("show-temporary-password", "Enter");
    assertThat(at("temporary-password")).isVisible();
    moveToAndPress("back", "Enter");
    page.waitForURL("**/staff-members");

    moveToAndPress("stop-" + added, "Enter");
    assertThat(at("cancel")).isFocused();
    moveToAndPress("confirm", "Enter");
    assertThat(at("notice")).containsText("担当者 " + added + " を停止しました。");

    page.navigate("/operation-log");
    moveTo("staff");
    choose(firstLetter);
    moveToAndPress("search", "Enter");
    page.waitForURL("**/operation-log?**staff=" + worker + "**");
    // 初めの準備で自分のパスワードを決めた記録と、仕入先の登録の 2 件。
    assertThat(at("entry")).hasCount(2);
    assertThat(at("entry").first()).containsText("仕入先を登録");
  }

  @Test
  @DisplayName("実行のボタンを 2 回押しても、1 回だけ送る")
  void executesOnce() {
    addEverything();
    logIn();
    page.navigate("/basic-info/items/BA001/edit");
    at("stop").click();
    assertThat(at("confirm")).isVisible();
    var posts = new AtomicInteger();
    page.route(
        "**/items/BA001/stop**",
        route -> {
          posts.incrementAndGet();
          // 答えが返る前の見え方を確かめるため、止めたままにする。
        });

    var state =
        page.evaluate(
            """
            () => {
              const confirm = document.querySelector('[data-testid=confirm]');
              confirm.click();
              confirm.click();
              return confirm.getAttribute('aria-busy');
            }
            """);

    assertThat(state).isEqualTo("true");
    page.waitForTimeout(300);
    assertThat(posts.get()).isEqualTo(1);
  }

  @Test
  @DisplayName("JavaScript が使えなくても、同じ確かめを画面で見て、停止、解除、担当者の停止ができる（NFR12.3）")
  void worksWithoutJavaScript() {
    addEverything();
    var staffId = staffIdOf("nojs");
    Staff.createWithPassword(app, staffId, "山田", false);
    useContext(contextOptions().setJavaScriptEnabled(false));
    logIn();
    page.navigate("/basic-info/items");
    at("edit-BA001").click();
    at("stop").click();
    assertThat(page.locator("h1")).hasText("BA001 を停止しますか");
    assertThat(page.locator("main")).containsText("在庫 0本 / 出荷前の受注 0件 / 入荷前の発注 0件");
    at("cancel").click();
    assertThat(page.locator("h1")).hasText("単品を直す");
    at("stop").click();
    at("confirm").click();
    assertThat(at("notice")).containsText("単品 BA001 を停止しました。");

    at("includes-stopped").check();
    at("apply-includes-stopped").click();
    at("edit-BA001").click();
    at("resume").click();
    assertThat(at("notice")).containsText("単品 BA001 の停止を解除しました。");

    page.navigate("/staff-members");
    at("stop-" + staffId).click();
    at("confirm").click();
    assertThat(at("notice")).containsText("を停止しました。");
  }

  @Test
  @DisplayName("足した画面は、ふつうの状態、誤り、小窓のどれにも、WCAG 2.1 AA の違反がない（NFR11.3）")
  void hasNoAccessibilityViolations() {
    addEverything();
    logIn();
    for (var path : ADDED_SCREENS) {
      page.navigate(path);
      assertAccessible(path);
      assertThat(page.locator("h1")).hasCount(1);
    }
    page.navigate("/basic-info/shop-contact");
    save();
    assertThat(at("error-summary")).isVisible();
    assertAccessible("店の連絡先の誤り");
    page.navigate("/basic-info/items/BA001/edit");
    at("stop").click();
    assertThat(at("confirm")).isVisible();
    assertAccessible("停止の小窓");
    page.navigate("/staff-members/new");
    at("staffId").fill(staffIdOf("axe"));
    at("name").fill("佐々木");
    save();
    at("show-temporary-password").click();
    assertAccessible("仮のパスワード");
  }

  @Test
  @DisplayName("幅 360 でも 1,280 でも、横にはみ出さず、小窓が画面に収まる（NFR12.3）")
  void fitsWidths() {
    addEverything();
    logIn();
    for (var width : List.of(1280, 640, 360)) {
      page.setViewportSize(width, 740);
      for (var path : ADDED_SCREENS) {
        page.navigate(path);
        assertNoHorizontalOverflow();
      }
      page.navigate("/basic-info/items/BA001/edit");
      at("stop").click();
      assertThat(at("confirm")).isVisible();
      var box = Objects.requireNonNull(page.locator("dialog[open]").boundingBox());
      assertThat(box.width).isEqualTo(width == 360 ? 328 : 480);
      assertThat(box.height).isLessThanOrEqualTo(740);
      assertNoHorizontalOverflow();
    }
  }

  @Test
  @DisplayName("写真が 50 枚ある一覧を開いても、受け取る量は 2 MB 以下（NFR1.9）")
  void staysSmallWithPhotos() {
    var supplier = addSupplier("花の市場");
    addItem("BA001", "バラ 赤", supplier, 3);
    for (var i = 1; i <= 50; i++) {
      addProduct("HT%03d".formatted(i), "花束 " + i, Pictures.jpeg(Pictures.photo(1200, 900, i)));
    }
    logIn();
    // 何も覚えていないブラウザで開く。
    useContext(contextOptions().setStorageState(context.storageState()));
    var requests = new ArrayList<Request>();
    page.onRequestFinished(requests::add);
    page.navigate("/basic-info/products");
    assertThat(page.locator("tbody tr")).hasCount(50);
    for (var i = 1; i <= 50; i++) {
      at("row-HT%03d".formatted(i)).scrollIntoViewIfNeeded();
    }
    page.waitForLoadState(LoadState.NETWORKIDLE);
    page.waitForCondition(() ->
        requests.stream().filter(one -> one.url().contains("/product-photos/")).count() == 50);

    var total =
        requests.stream()
            .mapToInt(one -> one.sizes().responseBodySize + one.sizes().responseHeadersSize)
            .sum();
    System.out.println("写真 50 枚の一覧 " + engine + ": " + total + " バイト");
    assertThat(total).isPositive().isLessThanOrEqualTo(2 * 1024 * 1024);
  }
}
