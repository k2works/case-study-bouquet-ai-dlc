package bouquet.privacy;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.shared.ServiceFlag;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import bouquet.testing.WebClient;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

@Tag("u8")
@DisplayName("休止の間は、すべての入口を 503 で断る（BR48.1。NFR3.47、NFR3.54、NFR10.41、NFR1.56）")
class ServiceStateFilterTest {
  private static TestApp app;
  private static WebClient browser;
  private static ServiceFlag flag;

  @BeforeAll
  static void start() {
    var database = TestDatabase.migrated();
    app =
        TestApp.web(
            database.app(),
            new TestClock("2026-12-25T17:00:00Z"),
            "bouquet.ledger.directory=" + Path.of("build", "tmp", "ledger-filter-tests"));
    browser = new WebClient(app.port());
    flag = app.get(ServiceFlag.class);
  }

  @AfterAll
  static void stop() {
    app.close();
  }

  @AfterEach
  void reopen() {
    flag.clear();
  }

  /** 製品のすべての入口（経路と方法）を、対応表から自動で作る。 */
  private static List<String[]> everyEntrance() {
    var mapping = app.get(RequestMappingHandlerMapping.class);
    var entrances = new ArrayList<String[]>();
    mapping
        .getHandlerMethods()
        .keySet()
        .forEach(info -> {
          var patterns =
              info.getPathPatternsCondition() == null
                  ? java.util.Set.<String>of()
                  : info.getPathPatternsCondition().getPatternValues();
          var methods = info.getMethodsCondition().getMethods();
          for (var pattern : patterns) {
            var path = pattern.replaceAll("\\{[^}]*\\}", "x").replaceAll("/\\*\\*", "/x");
            if (methods.isEmpty()) {
              entrances.add(new String[] {"GET", path});
            }
            for (var method : methods) {
              entrances.add(
                  new String[] {method == RequestMethod.GET ? "GET" : method.name(), path});
            }
          }
        });
    return entrances;
  }

  private static boolean isStillOpen(String path) {
    return path.equals("/health/live")
        || path.equals("/health/ready")
        || path.startsWith("/assets/");
  }

  @Test
  @DisplayName("休止でなければ、動いているかの確かめは UP で、画面はふだんどおり")
  void normalWhenOpen() {
    assertThat(browser.get("/health/ready").body()).isEqualTo("UP");
    assertThat(browser.get("/login").statusCode()).isNotEqualTo(503);
  }

  @Test
  @DisplayName("休止の間、対応表のすべての入口と、存在しない経路が 503（Retry-After 300、no-store）。理由を出さない")
  void everyEntranceIsRefused() {
    flag.suspend(ServiceFlag.RESTORING);
    var entrances = everyEntrance();
    assertThat(entrances).isNotEmpty();

    var checked = 0;
    var extra =
        List.of(new String[] {"GET", "/no-such-path"}, new String[] {"GET", "/shop/no-such-path"});
    var all = new ArrayList<>(entrances);
    all.addAll(extra);
    for (var entrance : all) {
      var path = entrance[1];
      if (isStillOpen(path)) {
        continue;
      }
      var response = browser.send(entrance[0], path);
      assertThat(response.statusCode()).as("%s %s", entrance[0], path).isEqualTo(503);
      assertThat(response.headers().firstValue("Retry-After")).contains("300");
      assertThat(response.headers().firstValue("Cache-Control")).contains("no-store");
      assertThat(response.body())
          .contains("lang=\"ja\"", "role=\"status\"")
          .doesNotContain("restoring", "redoing", "marker");
      checked++;
    }
    assertThat(checked).isGreaterThan(30);
  }

  @Test
  @DisplayName("社内向けと得意先向けで文言が違う。どちらも休止の理由を出さない")
  void wordingForEachSide() {
    flag.suspend(ServiceFlag.REDOING);

    assertThat(browser.get("/orders").body()).contains("ただいま休止しています。管理者に連絡してください。");
    assertThat(browser.get("/shop").body()).contains("ただいま休止しています。しばらくしてから、もう一度お試しください。");
  }

  @Test
  @DisplayName("休止の間も、動いているかの確かめ（live と ready）と、見た目のファイルは通る。ready は UP suspended で保存場所に触れない")
  void healthAndAssetsStayOpen() {
    flag.suspend(ServiceFlag.RESTORING);

    assertThat(browser.get("/health/live").body()).isEqualTo("UP");
    var ready = browser.get("/health/ready");
    assertThat(ready.statusCode()).isEqualTo(200);
    assertThat(ready.body()).isEqualTo("UP suspended");
    assertThat(browser.get("/assets/none.css").statusCode()).isNotEqualTo(503);
  }
}
