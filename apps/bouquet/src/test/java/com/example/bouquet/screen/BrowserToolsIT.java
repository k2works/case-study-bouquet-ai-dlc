package com.example.bouquet.screen;

import static org.assertj.core.api.Assertions.assertThat;

import com.deque.html.axecore.playwright.AxeBuilder;
import com.microsoft.playwright.Page;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** PC のブラウザーと axe が動くこと、axe が違反を見つけることを確かめる。 */
@Tag("u1")
@DisplayName("画面の試験の道具")
class BrowserToolsIT {

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("名前のない入力欄を、axe が違反として見つける")
  void axeFindsUnnamedField(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = browsers.newPage(1280);
      page.setContent("<!DOCTYPE html><html lang=\"ja\"><title>試験</title><input></html>");

      assertThat(new AxeBuilder(page).analyze().getViolations())
          .extracting(violation -> violation.getId())
          .contains("label");
    }
  }
}
