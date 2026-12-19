package com.bouquet;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.deque.html.axecore.playwright.AxeBuilder;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import org.assertj.core.api.SoftAssertions;

/** 画面の検査です。axe の違反が 0 件で、今の幅で横スクロールが出ないことを確かめます。結果は最後にまとめて出します。 */
final class ScreenInspection {

  private final SoftAssertions softly = new SoftAssertions();

  /** 誤りのある画面です。知らせがあり、決まった場所へ移っていて、題名で誤りだと分かることも確かめます。 */
  void inspectError(String screen, Page page, Locator focused) {
    assertThat(page.getByRole(AriaRole.ALERT)).isVisible();
    assertThat(focused).isFocused();
    assertThat(page.title()).startsWith("誤り：");
    inspect(screen + "（誤り）", page);
  }

  void inspect(String screen, Page page) {
    page.waitForLoadState();
    softly
        .assertThat(new AxeBuilder(page).analyze().getViolations())
        .as(screen + " の axe の違反")
        .extracting(rule -> rule.getId() + " " + rule.getNodes().getFirst().getHtml())
        .isEmpty();
    softly
        .assertThat(page.evaluate("document.documentElement.scrollWidth - innerWidth"))
        .as(screen + " の横にはみ出した幅")
        .isEqualTo(0);
    softly.assertThat(page.locator("h1").count()).as(screen + " の h1 の数").isEqualTo(1);
    // 見た目（mockups.html の緑）が付いていること
    softly
        .assertThat(
            page.locator(".primary, .brand").first().evaluate("e => getComputedStyle(e).color"))
        .as(screen + " の見た目")
        .isIn("rgb(22, 68, 49)", "rgb(255, 255, 255)");
  }

  void assertAll() {
    softly.assertAll();
  }
}
