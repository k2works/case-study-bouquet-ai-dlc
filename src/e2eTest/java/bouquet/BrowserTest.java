package bouquet;

import static org.assertj.core.api.Assertions.assertThat;

import com.microsoft.playwright.Playwright;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u1")
@DisplayName("テスト用のブラウザ（NFR12.2）")
class BrowserTest {

  @Test
  @DisplayName("Chromium と WebKit で画面を開ける")
  void opensPageInBothBrowsers() {
    try (var playwright = Playwright.create()) {
      for (var type :
          new com.microsoft.playwright.BrowserType[] {playwright.chromium(), playwright.webkit()}) {
        try (var browser = type.launch()) {
          var page = browser.newPage();
          page.setContent("<title>花束</title>");
          System.out.println(type.name() + " " + browser.version() + " " + type.executablePath());
          assertThat(page.title()).isEqualTo("花束");
        }
      }
    }
  }
}
