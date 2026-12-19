package com.example.bouquet.screen;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.microsoft.playwright.Page;
import com.microsoft.playwright.Route;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** 設計が頼っているブラウザーの動きを、試験だけの画面で確かめる（RD12、RD16）。 */
@Tag("u2")
@DisplayName("ブラウザーの前提")
class BrowserPremiseIT {

  /** 本物のあて先ではない。ブラウザーの側で受け止めて答える。 */
  private static final String ADDRESS = "http://premise.test/";

  private static final String FORM =
      """
      <!DOCTYPE html>
      <html lang="ja"><head><title>試験</title></head><body><main><h1>試験</h1>
      <form method="post" action="/sent">
        <button type="submit" disabled hidden></button>
        <label>1 つめ<input name="first" data-testid="first"></label>
        <button type="submit" name="pressed" value="one" data-testid="save-first">1 つめを保存</button>
        <label>2 つめ<input name="second" data-testid="second"></label>
        <button type="submit" name="pressed" value="two" data-testid="save-second">2 つめを保存</button>
      </form></main></body></html>
      """;

  private static final String DIALOG =
      """
      <!DOCTYPE html>
      <html lang="ja"><head><title>試験</title></head><body><main><h1>試験</h1>
      <button type="button" data-testid="opener">開く</button>
      <dialog aria-labelledby="heading" data-testid="dialog">
        <h2 id="heading">窓の見出し</h2>
        <label>日<input type="date" data-testid="date" autofocus></label>
        <button type="button">やめる</button>
      </dialog></main></body></html>
      """;

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("先頭の送信ボタンが押せなければ、JavaScript なしの Enter では何も送らない。押したボタンの送信はできる")
  void enterSendsNothingWhenFirstButtonIsDisabled(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = browsers.newPageWithoutScripts(1280);
      List<String> sent = new ArrayList<>();
      page.route(
          ADDRESS + "**",
          route -> {
            if (route.request().method().equals("POST")) {
              sent.add(route.request().postData());
            }
            route.fulfill(
                new Route.FulfillOptions()
                    .setContentType("text/html; charset=UTF-8")
                    .setBody(FORM));
          });
      page.navigate(ADDRESS);

      for (String field : List.of("first", "second")) {
        page.getByTestId(field).fill("1");
        page.getByTestId(field).press("Enter");
      }
      // Enter で送られていれば、押したボタンの送信より先に並ぶ
      page.getByTestId("save-second").click();
      page.waitForURL(ADDRESS + "sent");

      assertThat(sent).containsExactly("first=1&second=1&pressed=two");
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("dialog は、開くと中の欄に移り、後ろを操作させず、Esc で閉じて元のボタンに戻る。axe の違反もない")
  void dialogWorksWithKeyboard(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = browsers.newPage(1280);
      page.setContent(DIALOG);
      page.getByTestId("opener").focus();

      page.getByTestId("dialog").evaluate("dialog => dialog.showModal()");

      assertThat(page.getByTestId("dialog")).isVisible();
      assertThat(Browsers.focused(page)).isEqualTo("date");
      page.getByTestId("opener").evaluate("opener => opener.focus()");
      assertThat(Browsers.focused(page)).isEqualTo("date");
      Browsers.assertAccessible(page);

      page.keyboard().press("Escape");
      assertThat(page.getByTestId("dialog")).isHidden();
      assertThat(Browsers.focused(page)).isEqualTo("opener");
    }
  }
}
