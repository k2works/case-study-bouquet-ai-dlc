package bouquet.performance;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.stockplanning.StockPlanning;
import bouquet.testing.Staff;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import bouquet.testing.Together;
import bouquet.testing.WebClient;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Playwright;
import java.io.IOException;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u1")
@DisplayName("規模のデータでの速さ（NFR1.1 から NFR1.4、NFR2.1 から NFR2.3）")
class ScalePerformance {
  private static final LocalDate TODAY = LocalDate.of(2026, 4, 1);
  private static final Duration SCREEN_LIMIT = Duration.ofSeconds(2);
  private static final Duration FORECAST_LIMIT = Duration.ofSeconds(1);
  private static final int PEOPLE = 10;
  private static final int ROUNDS = 21;
  private static final Pattern VERSION = Pattern.compile("name=\"version\" value=\"(\\d+)\"");
  private static final Pattern SUPPLIER_ID =
      Pattern.compile("name=\"supplierId\" value=\"([^\"]+)\"");

  private static final Measurements MEASUREMENTS = new Measurements();
  private static TestDatabase database;
  private static TestApp app;

  @BeforeAll
  static void startApp() {
    database = TestDatabase.durable();
    app = TestApp.web(database.app(), new TestClock("2026-04-01T00:15:00Z"));
    Staff.createSatoWithPassword(app);
    ScaleData.insert(database.asOwner(), TODAY);
  }

  @AfterAll
  static void writeResults() throws IOException {
    app.close();
    database.container().stop();
    MEASUREMENTS.write(Path.of("build/reports/performance/u1.md"), "U1 の速さの測定", ScaleData.COUNTS);
  }

  @Test
  @DisplayName("10 人が同時に使っても、どの操作も 95% が 2 秒以内")
  void servesTenPeople() {
    var results =
        Together.run(
            PEOPLE,
            person -> {
              for (var round = 0; round < ROUNDS; round++) {
                new Person(person, round).work();
              }
              return "終わり";
            },
            Duration.ofMinutes(10));

    assertThat(results).containsOnly("終わり");
    MEASUREMENTS.assertWithin("受け付け", PEOPLE * 20, SCREEN_LIMIT);
  }

  @Test
  @DisplayName("10 人が始まりをそろえてログインしても、95% が 2 秒以内（NFR1.4）")
  void logsInTenPeopleAtOnce() {
    for (var round = 0; round < ROUNDS; round++) {
      var number = round;
      var results =
          Together.run(
              PEOPLE,
              person -> {
                new Person(person, number).logIn("ログイン（10 人そろって）");
                return "終わり";
              });
      assertThat(results).containsOnly("終わり");
    }
    MEASUREMENTS.assertWithin("受け付け 操作 ログイン（10 人そろって）", PEOPLE * 20, SCREEN_LIMIT);
  }

  @Test
  @DisplayName("単品 100 種、90 日分の在庫予定は、95% が 1 秒以内")
  void forecastsAllItems() {
    var planning = app.get(StockPlanning.class);
    for (var i = 0; i < 120; i++) {
      var forecasts =
          MEASUREMENTS.measure("部品 在庫予定 100 種 90 日", () -> planning.getForecast(null, TODAY, 90));
      assertThat(forecasts.value()).hasSizeGreaterThanOrEqualTo(100);
    }
    MEASUREMENTS.assertWithin("部品", 100, FORECAST_LIMIT);
  }

  @Test
  @DisplayName("押してから画面に出るまで、S8 と S3-1 は 95% が 2 秒以内")
  void showsScreens() {
    try (var playwright = Playwright.create();
        var browser = playwright.chromium().launch()) {
      var page =
          browser.newPage(
              new Browser.NewPageOptions().setBaseURL("http://127.0.0.1:" + app.port()));
      page.navigate("/login");
      page.getByTestId("staff-id").fill(Staff.SATO);
      page.getByTestId("password").fill(Staff.PASSWORD);
      page.getByTestId("log-in").click();
      page.waitForURL("**/basic-info/products");
      for (var i = 0; i < 20; i++) {
        MEASUREMENTS.measure(
            "画面 S8 単品の一覧",
            () -> {
              page.getByTestId("tab-items").click();
              page.waitForURL("**/basic-info/items**");
              return seen(page.locator("h2"));
            });
        MEASUREMENTS.measure(
            "画面 S3-1 日別の表",
            () -> {
              page.getByText("在庫予定を見る").first().click();
              page.waitForURL("**/forecast**");
              return seen(page.locator("h1"));
            });
        page.navigate("/basic-info/products");
      }
    }
    MEASUREMENTS.assertWithin("画面", 20, SCREEN_LIMIT);
  }

  private static Locator seen(Locator heading) {
    heading.first().waitFor();
    return heading;
  }

  /** 1 人の担当者の、1 回りの仕事。 */
  private static final class Person {
    private final WebClient browser = new WebClient(app.port());
    private final int person;
    private final String staffId;
    private final String code;
    private final String itemCode;

    Person(int person, int round) {
      this.person = person;
      staffId = person == 0 ? Staff.SATO : "load-" + person;
      code = "NEW-%d-%d".formatted(person, round);
      // 停止中の単品は、新しい商品の構成には選べない（BR8.6）。
      itemCode = "LOAD-%03d".formatted((person * 10 + round) % ScaleData.ACTIVE_ITEMS);
    }

    void logIn(String about) {
      browser.get("/login");
      save(about, "/login", "staffId", staffId, "password", Staff.PASSWORD);
    }

    void work() {
      logIn("ログイン");
      show("S8 商品の一覧", "/basic-info/products");
      show("S8 単品の一覧", "/basic-info/items?page=2");
      show("S8 仕入先の一覧", "/basic-info/suppliers");
      show("S3-1 日別の表 14日", "/items/" + itemCode + "/forecast");
      show("S3-1 日別の表 90日", "/items/" + itemCode + "/forecast?days=90&columns=all");
      workOnSupplier();
      workOnItem();
      workOnProduct();
    }

    private void workOnSupplier() {
      var id = find(SUPPLIER_ID, show("S8 仕入先の追加", "/basic-info/suppliers/new"));
      save(
          "仕入先の登録",
          "/basic-info/suppliers/new",
          "supplierId",
          id,
          "name",
          "仕入先 " + code,
          "contact",
          "03");
      var edit = "/basic-info/suppliers/" + id + "/edit";
      var version = find(VERSION, show("S8 仕入先の変更", edit));
      save("仕入先の変更", edit, "version", version, "name", "仕入先 " + code, "contact", "04");
    }

    private void workOnItem() {
      show("S8 単品の追加", "/basic-info/items/new");
      save("単品の登録", "/basic-info/items/new", itemFields("itemCode", code, "3"));
      var edit = "/basic-info/items/" + code + "/edit";
      var version = find(VERSION, show("S8 単品の変更", edit));
      save("単品の変更", edit, itemFields("version", version, "4"));
    }

    private String[] itemFields(String keyName, String keyValue, String shelfLifeDays) {
      return new String[] {
        keyName,
        keyValue,
        "name",
        "単品 " + code,
        "supplierId",
        "LOAD-" + (person + 1),
        "shelfLifeDays",
        shelfLifeDays,
        "leadTimeDays",
        "2",
        "purchaseUnit",
        "100"
      };
    }

    private void workOnProduct() {
      show("S1-2 商品の追加", "/basic-info/products/new");
      save("商品の登録", "/basic-info/products/new", productFields("productCode", code, "3300"));
      var edit = "/basic-info/products/" + code + "/edit";
      var version = find(VERSION, show("S1-2 商品の変更", edit));
      save("商品の変更", edit, productFields("version", version, "3500"));
    }

    private String[] productFields(String keyName, String keyValue, String price) {
      return new String[] {
        keyName,
        keyValue,
        "name",
        "商品 " + code,
        "description",
        "",
        "priceIncludingTax",
        price,
        "recipeItem",
        itemCode,
        "recipeQuantity",
        "4",
        "action",
        "save"
      };
    }

    private HttpResponse<String> show(String about, String path) {
      var response = MEASUREMENTS.measure("受け付け 表示 " + about, () -> browser.get(path));
      assertThat(response.statusCode()).as(path).isEqualTo(200);
      return response;
    }

    private void save(String about, String path, String... fields) {
      var response = MEASUREMENTS.measure("受け付け 操作 " + about, () -> browser.post(path, fields));
      assertThat(List.of(302, 303)).as(path).contains(response.statusCode());
      assertThat(WebClient.locationOf(response)).startsWith("/basic-info/");
    }

    private static String find(Pattern pattern, HttpResponse<String> response) {
      var matcher = pattern.matcher(response.body());
      assertThat(matcher.find()).as(pattern.pattern()).isTrue();
      return matcher.group(1);
    }
  }
}
