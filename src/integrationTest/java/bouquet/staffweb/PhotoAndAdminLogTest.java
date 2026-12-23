package bouquet.staffweb;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.catalog.Catalog;
import bouquet.catalog.ShopContactInput;
import bouquet.catalog.ShopContacts;
import bouquet.shared.Actor;
import bouquet.testing.Fixtures;
import bouquet.testing.Pictures;
import bouquet.testing.Staff;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import bouquet.testing.TestLog;
import bouquet.testing.WebClient;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@Tag("u2")
@DisplayName("写真と管理者だけの入口の、動作の記録（NFR4.7、NFR10.7、NFR10.9）")
class PhotoAndAdminLogTest {
  private static final Pattern PASSWORD =
      Pattern.compile("data-testid=\"temporary-password\"[^>]*>([^<]+)<");

  @TempDir private Path directory;

  private final TestDatabase database = TestDatabase.migrated();

  @Test
  @DisplayName("管理者でない人が担当者の画面を開いたら、断った理由と担当者 ID を、警告として残す")
  void warnsAdminOnly() throws IOException {
    try (var app = start()) {
      Staff.createSatoWithPassword(app);
      Staff.createWithPassword(app, "tanaka", "田中", false);
      var browser = new WebClient(app.port());
      browser.logIn("tanaka", Staff.PASSWORD);
      browser.get("/staff-members/himitsu/edit");
      browser.get("/operation-log?kind=himitsu");
    }

    var lines = log().events("request.completed");
    var refused = lines.get(lines.size() - 2);
    assertThat(refused.get("level").asString()).isEqualTo("WARN");
    assertThat(refused.get("refusal").asString()).isEqualTo("admin-only");
    assertThat(refused.get("staffId").asString()).isEqualTo("tanaka");
    assertThat(refused.get("route").asString()).isEqualTo("/staff-members/{staffId}/edit");
    assertThat(lines.getLast().get("level").asString()).isEqualTo("INFO");
    assertThat(log().text()).doesNotContain("himitsu", "田中");
  }

  @Test
  @DisplayName("写真を置けないことと、中身がないことは、写真の番号で残し、要求と同じ番号で探せる")
  void logsPhotoFailures() throws IOException {
    var photos = directory.resolve("photos");
    String photoId;
    try (var app = start()) {
      Fixtures.item(database.asOwner(), "BA001", 3);
      Staff.createSatoWithPassword(app);
      var browser = new WebClient(app.port());
      browser.logIn(Staff.SATO, Staff.PASSWORD);
      browser.get("/basic-info/products/new");
      assertThat(register(browser, "HT001")).isEqualTo(303);
      photoId = app.get(Catalog.class).findProduct("HT001").orElseThrow().photo();
      Files.move(photos, directory.resolve("away"));
      assertThat(browser.get("/product-photos/" + photoId).statusCode()).isEqualTo(404);
      Files.writeString(photos, "場所の代わりのファイル");
      assertThat(register(browser, "HT002")).isEqualTo(503);
    }

    var missing = log().last("photo.missing");
    assertThat(missing.get("level").asString()).isEqualTo("WARN");
    assertThat(missing.get("photoId").asString()).isEqualTo(photoId);
    var failed = log().last("photo.store-failed");
    assertThat(failed.get("level").asString()).isEqualTo("ERROR");
    assertThat(failed.get("photoId").asString()).matches("[0-9a-f]{32}").isNotEqualTo(photoId);
    assertThat(failed.get("requestId").asString())
        .isEqualTo(log().last("request.completed").get("requestId").asString());
    assertThat(log().text()).doesNotContain("himitsu");
  }

  @Test
  @DisplayName("仮のパスワード、氏名、電話番号、写真のファイルの名前は、動作の記録に残さない")
  void neverLogsSecrets() throws IOException {
    String password;
    try (var app = start()) {
      Fixtures.item(database.asOwner(), "BA001", 3);
      Staff.createSatoWithPassword(app);
      var browser = new WebClient(app.port());
      browser.logIn(Staff.SATO, Staff.PASSWORD);
      browser.get("/staff-members/new");
      var answer = browser.post("/staff-members/new", "staffId", "kato", "name", "himitsu 加藤");
      var found = PASSWORD.matcher(answer.body());
      assertThat(found.find()).isTrue();
      password = found.group(1);
      register(browser, "HT001");
      app.get(ShopContacts.class)
          .save(Actor.staff(Staff.SATO, true), null, new ShopContactInput("03-9876-5432", "昼"))
          .value();
    }

    assertThat(log().text()).doesNotContain(password, "himitsu", "加藤", "9876", Staff.PASSWORD);
  }

  private TestApp start() {
    return TestApp.web(
        database.app(),
        new TestClock("2026-04-06T00:20:00Z"),
        "bouquet.photo-directory=" + directory.resolve("photos"),
        "bouquet.log-directory=" + directory.resolve("logs"));
  }

  private TestLog log() throws IOException {
    return TestLog.read(directory.resolve("logs"));
  }

  private static int register(WebClient browser, String productCode) {
    return browser
        .postWithPhotos(
            "/basic-info/products/new",
            List.of(Pictures.jpeg(Pictures.fourColors(80, 40))),
            "productCode",
            productCode,
            "name",
            "himitsu のブーケ",
            "priceIncludingTax",
            "3300",
            "recipeItem",
            "BA001",
            "recipeQuantity",
            "4")
        .statusCode();
  }
}
