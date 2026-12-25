package com.example.bouquet.screen;

import static org.assertj.core.api.Assertions.assertThat;

import com.deque.html.axecore.playwright.AxeBuilder;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import java.util.Map;

/** 画面の試験で使う、PC にあるブラウザー。どちらかがなければ、飛ばさずに失敗する。 */
public final class Browsers implements AutoCloseable {

  private static final int HEIGHT = 800;
  private static final double LIMIT_MILLIS = 5_000;

  private final Playwright playwright;
  private final Browser browser;

  private Browsers(Playwright playwright, Browser browser) {
    this.playwright = playwright;
    this.browser = browser;
  }

  /** ブラウザーを開く。chrome か msedge を指定する（NFR10.1）。 */
  public static Browsers open(String channel) {
    // ブラウザーの取り寄せは止め、PC に入っているものだけを使う
    Playwright playwright =
        Playwright.create(
            new Playwright.CreateOptions().setEnv(Map.of("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD", "1")));
    try {
      Browser browser =
          playwright.chromium().launch(new BrowserType.LaunchOptions().setChannel(channel));
      System.out.println("画面の試験のブラウザー: " + channel + " " + browser.version());
      return new Browsers(playwright, browser);
    } catch (RuntimeException e) {
      playwright.close();
      throw e;
    }
  }

  /** クッキーを分けた新しい画面を、決めた幅で開く。 */
  public Page newPage(int width) {
    Page page = browser.newPage(new Browser.NewPageOptions().setViewportSize(width, HEIGHT));
    page.setDefaultTimeout(LIMIT_MILLIS);
    return page;
  }

  /** クッキーと保存場所を分け合う画面（同じブラウザーのタブ）を開ける、新しいまとまりを、決めた幅で作る。 */
  public BrowserContext newContext(int width) {
    BrowserContext context =
        browser.newContext(new Browser.NewContextOptions().setViewportSize(width, HEIGHT));
    context.setDefaultTimeout(LIMIT_MILLIS);
    return context;
  }

  /** JavaScript を止めた新しい画面を、決めた幅で開く。 */
  public Page newPageWithoutScripts(int width) {
    Page page =
        browser.newPage(
            new Browser.NewPageOptions()
                .setViewportSize(width, HEIGHT)
                .setJavaScriptEnabled(false));
    page.setDefaultTimeout(LIMIT_MILLIS);
    return page;
  }

  /** axe の違反が 1 つもないことを確かめる（NFR9.1）。 */
  public static void assertAccessible(Page page) {
    assertThat(new AxeBuilder(page).analyze().getViolations())
        .as(page.url())
        .extracting(violation -> violation.getId() + " " + violation.getNodes())
        .isEmpty();
  }

  /** 画面を横に動かさずに使えることを確かめる。 */
  public static void assertNoSidewaysScroll(Page page) {
    assertThat(page.evaluate("document.documentElement.scrollWidth <= window.innerWidth"))
        .as("%s の幅 %s", page.url(), page.viewportSize().width)
        .isEqualTo(true);
  }

  /** 今、操作の場所がある部品の data-testid。 */
  public static String focused(Page page) {
    return (String) page.evaluate("document.activeElement.dataset.testid ?? ''");
  }

  @Override
  public void close() {
    browser.close();
    playwright.close();
  }
}
