package bouquet.performance;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.testing.Pictures;
import bouquet.testing.Staff;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import bouquet.testing.Together;
import bouquet.testing.WebClient;
import java.io.IOException;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@Tag("u2")
@DisplayName("規模のデータでの、基本情報と担当者の速さ（NFR1.6 から NFR1.8、NFR2.4、NFR2.5）")
class CatalogAndStaffPerformance {
  private static final LocalDate TODAY = LocalDate.of(2026, 4, 1);
  private static final Duration LIMIT = Duration.ofSeconds(2);
  private static final Duration BIGGEST_PHOTO_LIMIT = Duration.ofSeconds(10);
  private static final int PEOPLE = 10;
  private static final int ROUNDS = 21;
  private static final int MEGABYTE = 1024 * 1024;
  private static final Pattern VERSION = Pattern.compile("name=\"version\" value=\"([^\"]+)\"");
  private static final Pattern PHOTO = Pattern.compile("name=\"readPhoto\" value=\"([^\"]*)\"");
  private static final Pattern SUPPLIER_ID =
      Pattern.compile("name=\"supplierId\" value=\"([^\"]+)\"");
  private static final Pattern TOTAL = Pattern.compile("data-testid=\"count\">(\\d+)件中");

  private static final Measurements MEASUREMENTS = new Measurements();

  @TempDir static Path photos;

  private static TestDatabase database;
  private static TestApp app;

  @BeforeAll
  static void startApp() throws IOException {
    database = TestDatabase.durable();
    app =
        TestApp.web(
            database.app(),
            new TestClock("2026-04-01T00:15:00Z"),
            "bouquet.photo-directory=" + photos);
    Staff.createSatoWithPassword(app);
    ScaleData.insert(database.asOwner(), TODAY);
    // 担当者の画面は、管理者だけが使える。
    database.asOwner().sql("UPDATE staff_member SET is_admin = true").update();
    storePhotos();
  }

  /** 規模のデータの写真 150 枚の中身を、仕組みが置く形で置く。 */
  private static void storePhotos() throws IOException {
    var large = Pictures.jpeg(Pictures.photo(1600, 1200, 1), 0.85f, false);
    var small = Pictures.jpeg(Pictures.photo(320, 240, 1), 0.85f, false);
    var photoIds =
        database.asOwner().sql("SELECT photo_id FROM product_photo").query(String.class).list();
    for (var photoId : photoIds) {
      Files.write(photos.resolve(photoId + ".jpg"), large);
      Files.write(photos.resolve(photoId + "-small.jpg"), small);
    }
  }

  @AfterAll
  static void writeResults() throws IOException {
    app.close();
    database.container().stop();
    MEASUREMENTS.write(Path.of("build/reports/performance/u2.md"), "U2 の速さの測定", ScaleData.COUNTS);
  }

  @Test
  @DisplayName("10 人が同時に使っても、停止、解除、削除、連絡先、担当者のどの操作も 95% が 2 秒以内")
  void servesTenPeople() {
    var results =
        Together.run(
            PEOPLE,
            person -> {
              var work = new Work(person);
              for (var round = 0; round < ROUNDS; round++) {
                work.goAround(round);
              }
              return "終わり";
            },
            Duration.ofMinutes(15));

    assertThat(results).containsOnly("終わり");
    MEASUREMENTS.assertWithin("受け付け", PEOPLE * 20, LIMIT);
  }

  @Test
  @DisplayName("1,200 万画素の写真を 3 人が同時に保存しても、95% が 2 秒以内")
  void savesPhotosOfThreePeople() {
    var photo = jpegUpTo(Pictures.photo(4000, 3000, 7), 4 * MEGABYTE, false);
    assertThat(photo.length).isGreaterThan(3 * MEGABYTE);

    var results =
        Together.run(
            3,
            person -> {
              var browser = logIn(person);
              for (var round = 0; round < 35; round++) {
                savePhoto(browser, "写真 1,200 万画素の保存（3 人が同時）", 10 + person, photo);
              }
              return "終わり";
            },
            Duration.ofMinutes(10));

    assertThat(results).containsOnly("終わり");
    MEASUREMENTS.assertWithin("写真 1,200 万画素", 100, LIMIT);
  }

  @Test
  @DisplayName("上限の 5,000 万画素の写真も、10 秒以内に保存する")
  void savesBiggestPhoto() {
    var photo = jpegUpTo(Pictures.photo(8000, 6250, 8), 5 * MEGABYTE, true);
    var browser = logIn(0);
    for (var i = 0; i < 5; i++) {
      savePhoto(browser, "写真 5,000 万画素の保存", 20, photo);
    }
    MEASUREMENTS.assertWithin("写真 5,000 万画素", 5, BIGGEST_PHOTO_LIMIT);
  }

  @Test
  @DisplayName("記録 10 万件で、どの条件でも、初めと最後のページの 95% が 2 秒以内")
  void searchesOperationLog() {
    var year = "from=" + TODAY.minusYears(1) + "&to=" + TODAY;
    var conditions =
        Map.of(
            "初めの 7 日分", "from=" + TODAY.minusDays(6) + "&to=" + TODAY,
            "1 年分", year,
            "1 年分の 1 人の担当者", year + "&staff=load-3",
            "1 年分の 1 つの種類", year + "&kind=item.stopped");

    var results =
        Together.run(
            PEOPLE,
            person -> {
              var browser = logIn(person);
              conditions.forEach((name, condition) -> {
                for (var i = 0; i < 6; i++) {
                  var first = search(browser, name + "、初めのページ", condition, 1);
                  var lastPage = (Integer.parseInt(find(TOTAL, first)) + 49) / 50;
                  assertThat(lastPage).isGreaterThan(1);
                  search(browser, name + "、最後のページ", condition, lastPage);
                }
              });
              return "終わり";
            },
            Duration.ofMinutes(10));

    assertThat(results).containsOnly("終わり");
    MEASUREMENTS.assertWithin("操作の記録", 50, LIMIT);
  }

  private static HttpResponse<String> search(
      WebClient browser, String about, String condition, int page) {
    var response =
        MEASUREMENTS.measure(
            "操作の記録 " + about, () -> browser.get("/operation-log?" + condition + "&page=" + page));
    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(response.body()).contains("規模のデータ");
    return response;
  }

  private static WebClient logIn(int person) {
    var browser = new WebClient(app.port());
    browser.get("/login");
    var response = browser.logIn(person == 0 ? Staff.SATO : "load-" + person, Staff.PASSWORD);
    assertThat(response.statusCode()).isEqualTo(303);
    return browser;
  }

  /** 商品の写真を、新しいものに替える。 */
  private static void savePhoto(WebClient browser, String about, int product, byte[] photo) {
    var path = "/basic-info/products/LOAD-P%03d/edit".formatted(product);
    var form = browser.get(path);
    var fields = productFields(product, "version", find(VERSION, form));
    fields.addAll(List.of("readPhoto", find(PHOTO, form), "photoDescription", "赤い花束"));
    var response =
        MEASUREMENTS.measure(
            about,
            () -> browser.postWithPhotos(path, List.of(photo), fields.toArray(String[]::new)));
    assertThat(response.statusCode()).isEqualTo(303);
    assertThat(WebClient.locationOf(response)).contains("saved=changed");
  }

  private static List<String> productFields(int itemNumber, String keyName, String keyValue) {
    return new ArrayList<>(
        List.of(
            keyName,
            keyValue,
            "name",
            "商品 " + itemNumber,
            "description",
            "",
            "priceIncludingTax",
            "3300",
            "recipeItem",
            "LOAD-%03d".formatted(itemNumber),
            "recipeQuantity",
            "4",
            "action",
            "save"));
  }

  /** 画質を少しずつ下げて、決まった大きさに収める。 */
  private static byte[] jpegUpTo(
      java.awt.image.BufferedImage image, int maxBytes, boolean isProgressive) {
    for (var quality = 0.95f; quality > 0.05f; quality -= 0.05f) {
      var file = Pictures.jpeg(image, quality, isProgressive);
      if (file.length <= maxBytes) {
        return file;
      }
    }
    throw new IllegalStateException("決まった大きさに収まりません。");
  }

  private static String find(Pattern pattern, HttpResponse<String> response) {
    var matcher = pattern.matcher(response.body());
    assertThat(matcher.find()).as(pattern.pattern()).isTrue();
    return matcher.group(1);
  }

  /** 1 人の管理者の仕事。 */
  private static final class Work {
    private final int person;
    private final WebClient browser;

    Work(int person) {
      this.person = person;
      browser = logIn(person);
    }

    void goAround(int round) {
      show("商品の一覧（停止中も示す）", "/basic-info/products?stopped=true");
      show("単品の一覧（停止中も示す）", "/basic-info/items?stopped=true&page=2");
      show("仕入先の一覧（停止中も示す）", "/basic-info/suppliers?stopped=true");
      stopAndResume("商品", "/basic-info/products/LOAD-P%03d".formatted(person));
      stopAndResume("単品", "/basic-info/items/LOAD-%03d".formatted(person * 5 + 40));
      var code = "U2-%d-%d".formatted(person, round);
      workOnSupplier(code);
      deleteItem(code);
      deleteProduct(code);
      saveContact(round);
      workOnStaff("new-%d-%d".formatted(person, round));
    }

    private void stopAndResume(String about, String path) {
      var version = find(VERSION, show(about + "の停止の小窓", path + "/stop"));
      save(about + "の停止", path + "/stop", "version", version);
      var stopped = find(VERSION, browser.get(path + "/edit?stopped=true"));
      save(about + "の停止の解除", path + "/resume", "version", stopped);
    }

    private void workOnSupplier(String code) {
      var id = find(SUPPLIER_ID, browser.get("/basic-info/suppliers/new"));
      var isRegistered =
          browser.post(
              "/basic-info/suppliers/new",
              "supplierId",
              id,
              "name",
              "仕入先 " + code,
              "contact",
              "03");
      assertThat(isRegistered.statusCode()).isEqualTo(303);
      stopAndResume("仕入先", "/basic-info/suppliers/" + id);
      delete("仕入先", "/basic-info/suppliers/" + id);
    }

    private void deleteItem(String code) {
      var response =
          browser.post(
              "/basic-info/items/new",
              "itemCode",
              code,
              "name",
              "単品 " + code,
              "supplierId",
              "LOAD-" + (person + 1),
              "shelfLifeDays",
              "3",
              "leadTimeDays",
              "2",
              "purchaseUnit",
              "100");
      assertThat(response.statusCode()).isEqualTo(303);
      delete("単品", "/basic-info/items/" + code);
    }

    private void deleteProduct(String code) {
      var response =
          browser.post(
              "/basic-info/products/new",
              productFields(person, "productCode", code).toArray(String[]::new));
      assertThat(response.statusCode()).isEqualTo(303);
      delete("商品", "/basic-info/products/" + code);
    }

    private void delete(String about, String path) {
      var version = find(VERSION, show(about + "の削除の小窓", path + "/delete"));
      save(about + "の削除", path + "/delete", "version", version);
    }

    /** 1 つしかないものを 10 人が変えるため、先に変わったと断られたら、読み直して送り直す。 */
    private void saveContact(int round) {
      for (var attempt = 0; attempt < 100; attempt++) {
        var version = find(VERSION, show("店の連絡先", "/basic-info/shop-contact"));
        var response =
            post(
                "店の連絡先の保存",
                "/basic-info/shop-contact",
                "version",
                version,
                "phoneNumber",
                "03-0000-%02d%02d".formatted(person, round),
                "receptionHours",
                "10時から 18時");
        if (response.statusCode() == 303) {
          return;
        }
        assertThat(response.statusCode()).isEqualTo(409);
      }
      throw new AssertionError("店の連絡先を保存できませんでした。");
    }

    private void workOnStaff(String staffId) {
      show("担当者の一覧", "/staff-members");
      show("担当者の追加", "/staff-members/new");
      receivePassword("担当者の登録", "/staff-members/new", "staffId", staffId, "name", "試し");
      var path = "/staff-members/" + staffId;
      var version = find(VERSION, show("担当者の変更", path + "/edit"));
      save("担当者の変更", path + "/edit", "version", version, "name", "試しの人");
      var issue = find(VERSION, show("仮のパスワードの小窓", path + "/temporary-password"));
      receivePassword("仮のパスワードの発行", path + "/temporary-password", "version", issue);
      var stop = find(VERSION, show("担当者の停止の小窓", path + "/stop"));
      save("担当者の停止", path + "/stop", "version", stop);
      var resume = find(VERSION, show("担当者の停止の解除の小窓", path + "/resume"));
      receivePassword("担当者の停止の解除", path + "/resume", "version", resume);
    }

    private HttpResponse<String> show(String about, String path) {
      var response = MEASUREMENTS.measure("受け付け 表示 " + about, () -> browser.get(path));
      assertThat(response.statusCode()).as(path).isEqualTo(200);
      return response;
    }

    private HttpResponse<String> post(String about, String path, String... fields) {
      return MEASUREMENTS.measure("受け付け 操作 " + about, () -> browser.post(path, fields));
    }

    private void save(String about, String path, String... fields) {
      assertThat(post(about, path, fields).statusCode()).as(path).isEqualTo(303);
    }

    /** 仮のパスワードは、次の画面に移らずに、答えの中で 1 回だけ示す。 */
    private void receivePassword(String about, String path, String... fields) {
      var response = post(about, path, fields);
      assertThat(response.statusCode()).as(path).isEqualTo(200);
      assertThat(response.body()).contains("temporary-password");
    }
  }
}
