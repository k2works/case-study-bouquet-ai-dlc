package com.example.bouquet.gateway;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.screen.Browsers;
import com.microsoft.playwright.Page;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** どの画面でも使う部品を、試験だけの画面に置いて確かめる。 */
@Tag("u1")
@DisplayName("画面の共通の部品")
class CommonPartsIT extends EntryTestApp {

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("誤りの一覧は、数と項目を示してそこへ移り、項目を選ぶとその欄に移る")
  void errorListLeadsToFields(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = openParts(browsers);

      assertThat(page.getByTestId("error-list")).containsText("2 か所を直してください");
      assertThat(Browsers.focused(page)).isEqualTo("error-list");
      page.keyboard().press("Tab");
      page.keyboard().press("Tab");
      page.keyboard().press("Enter");
      assertThat(Browsers.focused(page)).isEqualTo("field-second");
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("確認の窓は、戻るボタンから始まり、Tab が窓の中を回り、Esc で元のボタンに戻る")
  void dialogKeepsFocusInside(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = openParts(browsers);
      page.getByTestId("open-dialog").focus();
      page.keyboard().press("Enter");

      assertThat(page.getByTestId("dialog")).isVisible();
      assertThat(Browsers.focused(page)).isEqualTo("dialog-back");
      page.keyboard().press("Tab");
      assertThat(Browsers.focused(page)).isEqualTo("dialog-proceed");
      page.keyboard().press("Tab");
      assertThat(Browsers.focused(page)).isEqualTo("dialog-back");
      page.keyboard().press("Shift+Tab");
      assertThat(Browsers.focused(page)).isEqualTo("dialog-proceed");
      Browsers.assertAccessible(page);

      page.mouse().click(5, 5);
      assertThat(page.getByTestId("dialog")).isVisible();

      page.keyboard().press("Escape");
      assertThat(page.getByTestId("dialog")).isHidden();
      assertThat(Browsers.focused(page)).isEqualTo("open-dialog");

      page.getByTestId("open-dialog").click();
      page.getByTestId("dialog-back").click();
      assertThat(page.getByTestId("dialog")).isHidden();
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("知らせの枠は 3 種類あり、部品を並べても、axe の違反がなく、横に動かさずに使える")
  void partsAreAccessible(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = openParts(browsers);

      for (String kind : new String[] {"success", "info", "error"}) {
        assertThat(page.getByTestId("notice-" + kind)).hasCSS("border-left-width", "4px");
      }
      for (int width : new int[] {320, 800, 1280}) {
        page.setViewportSize(width, 800);
        Browsers.assertNoSidewaysScroll(page);
        Browsers.assertAccessible(page);
      }
    }
  }

  private Page openParts(Browsers browsers) {
    Page page = browsers.newPage(1280);
    page.navigate("http://127.0.0.1:" + port + "/probe/open/parts");
    return page;
  }
}
