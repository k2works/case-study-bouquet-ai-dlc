package com.bouquet;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.bouquet.shared.SessionToken;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.HttpBrowser;
import com.bouquet.testing.TestAccounts;
import com.bouquet.testing.TestShop;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Browser.NewContextOptions;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.options.Cookie;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;

/** 本物のブラウザーで画面を開くテストの土台です。失敗したときだけ、開いていた画面の写真を残します。動画と操作の記録は残しません。 */
abstract class BrowserTest extends DatabaseTest {

  /** 得意先向けの画面で確かめる幅です（NFR2.3）。 */
  static final int PHONE_WIDTH = 375;

  /** スタッフ向けの画面で確かめる幅です（NFR3.2）。 */
  static final int DESKTOP_WIDTH = 1280;

  private static Playwright playwright;
  private static Browser browser;

  @Autowired TestAccounts testAccounts;
  @Autowired TestShop shop;

  private final List<BrowserContext> contexts = new ArrayList<>();

  @RegisterExtension final AfterEachCallback closing = this::closeAll;

  @BeforeAll
  static void ブラウザーを動かす() {
    playwright = Playwright.create();
    playwright.selectors().setTestIdAttribute("data-testid");
    browser = playwright.chromium().launch();
  }

  @AfterAll
  static void ブラウザーを閉じる() {
    playwright.close();
  }

  /** 新しい利用者として、画面を 1 つ開けるようにします。 */
  Page open(int width, boolean javaScript) {
    BrowserContext context =
        browser.newContext(
            new NewContextOptions()
                .setBaseURL("http://127.0.0.1:" + port)
                .setLocale("ja-JP")
                .setViewportSize(width, 800)
                .setJavaScriptEnabled(javaScript));
    context.setDefaultTimeout(10_000);
    contexts.add(context);
    return context.newPage();
  }

  Page open(int width) {
    return open(width, true);
  }

  /** ログインした状態の利用者として、画面を 1 つ開けるようにします。 */
  Page open(int width, SessionToken token) {
    return open(width, true, token);
  }

  Page open(int width, boolean javaScript, SessionToken token) {
    Page page = open(width, javaScript);
    page.context()
        .addCookies(
            List.of(
                new Cookie(HttpBrowser.SESSION_COOKIE, token.value())
                    .setUrl("http://127.0.0.1:" + port)));
    return page;
  }

  /** 注文の入力を、マウスで入れます。 */
  static void fillOrder(Page page) {
    Hands hands = new Hands.Mouse(page);
    hands.enterDate("deliveryDate", 2026, 12, 25);
    hands.enter("recipientName", "例 花子");
    hands.enter("recipientAddress", "東京都例区例町 1-2-3");
    hands.enter("recipientPhone", "000-0000-0002");
    hands.enter("message", "お誕生日おめでとう");
  }

  static void assertPath(Page page, String path) {
    assertThat(page).hasURL(path);
  }

  static Locator main(Page page) {
    return page.locator("main");
  }

  private void closeAll(ExtensionContext test) {
    if (test.getExecutionException().isPresent()) {
      Path folder = Path.of(System.getProperty("bouquet.artifacts.dir"));
      String name = test.getRequiredTestMethod().getName();
      for (int i = 0; i < contexts.size(); i++) {
        for (Page page : contexts.get(i).pages()) {
          page.screenshot(
              new Page.ScreenshotOptions()
                  .setFullPage(true)
                  .setPath(folder.resolve(name + "-" + i + ".png")));
        }
      }
    }
    contexts.forEach(BrowserContext::close);
  }
}
