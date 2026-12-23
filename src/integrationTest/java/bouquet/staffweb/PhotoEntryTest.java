package bouquet.staffweb;

import static bouquet.testing.WebClient.locationOf;
import static org.assertj.core.api.Assertions.assertThat;

import bouquet.catalog.Catalog;
import bouquet.testing.Fixtures;
import bouquet.testing.Pictures;
import bouquet.testing.Staff;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import bouquet.testing.WebClient;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.Socket;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.simple.JdbcClient;

@Tag("u2")
@DisplayName("写真の入口と、送る大きさの上限（US1.3、BR9、NFR3.9 から NFR3.11、NFR4.5）")
class PhotoEntryTest {
  private static final byte[] JPEG = Pictures.jpeg(Pictures.fourColors(800, 400));

  @TempDir private static Path directory;

  private static JdbcClient owner;
  private static TestApp app;

  private WebClient browser;

  @BeforeAll
  static void start() {
    var database = TestDatabase.migrated();
    owner = database.asOwner();
    app =
        TestApp.web(
            database.app(),
            new TestClock("2026-04-06T00:20:00Z"),
            "bouquet.photo-directory=" + directory.resolve("photos"));
    Staff.createSatoWithPassword(app);
  }

  @AfterAll
  static void stop() {
    app.close();
  }

  @BeforeEach
  void open() {
    Fixtures.clearBusinessData(owner);
    Fixtures.item(owner, "BA001", 3);
    browser = new WebClient(app.port());
    browser.logIn(Staff.SATO, Staff.PASSWORD);
    browser.get("/basic-info/products/new");
  }

  // ---- 写真を読む ----

  @Test
  @DisplayName("付いている写真を、2 つの大きさで返し、その人のブラウザにだけ 1 日覚えさせる（BR9.6、NFR1.9）")
  void showsAttachedPhoto() {
    var path = "/product-photos/" + register("HT001", JPEG);

    var large = browser.getBytes(path);
    var small = browser.getBytes(path + "/small");

    assertThat(Pictures.read(large.body()).getWidth()).isEqualTo(800);
    assertThat(Pictures.read(small.body()).getWidth()).isEqualTo(320);
    for (var response : List.of(large, small)) {
      assertThat(header(response, "Content-Type")).isEqualTo("image/jpeg");
      assertThat(response.headers().allValues("Cache-Control"))
          .containsExactly("private, max-age=86400");
      assertThat(header(response, "X-Content-Type-Options")).isEqualTo("nosniff");
    }
  }

  @Test
  @DisplayName("ログインしていない人には、ある写真もない写真も、同じようにログインを求める（NFR3.9）")
  void requiresLogin() {
    var photoId = register("HT001", JPEG);
    var anonymous = new WebClient(app.port());

    for (var path : List.of(photoId, photoId + "/small", "0".repeat(32))) {
      var response = anonymous.get("/product-photos/" + path);
      assertThat(response.statusCode()).isEqualTo(303);
      assertThat(locationOf(response)).isEqualTo("/login?reason=not-logged-in");
    }
  }

  @Test
  @DisplayName("ない写真、外れた写真、形の違う番号は、同じ答えを返す（BR9.6、NFR3.9）")
  void hidesDetachedPhoto() {
    var photoId = register("HT001", JPEG);
    browser.get("/basic-info/products/HT001/edit");
    var removed = change("HT001", List.of(), "removePhoto", "true");
    assertThat(removed.statusCode()).isEqualTo(303);

    var detached = browser.get("/product-photos/" + photoId);

    assertThat(detached.statusCode()).isEqualTo(404);
    assertThat(header(detached, "Cache-Control")).isEqualTo("no-store");
    for (var other : List.of("0".repeat(32), "himitsu", "..%2e", "x".repeat(500))) {
      var response = browser.get("/product-photos/" + other);
      if (other.contains("%")) {
        assertThat(response.statusCode()).isBetween(400, 404);
        continue;
      }
      assertThat(response.statusCode()).as(other).isEqualTo(404);
      assertThat(withoutNumber(response)).isEqualTo(withoutNumber(detached));
    }
  }

  // ---- 大きさ ----

  @Test
  @DisplayName("写真を受け取る入口は 6 MB まで、ほかの入口は 1 MB までとする（NFR3.10）")
  void acceptsLargerRequestOnlyForPhotos() {
    var large = padded(JPEG, 5 * 1024 * 1024);

    assertThat(post("HT001", List.of(large)).statusCode()).isEqualTo(303);
    assertThat(browser.post("/basic-info/products/new", "name", "a".repeat(1_100_000)).statusCode())
        .isEqualTo(413);
    assertThat(browser.post("/basic-info/items/new", "name", "a".repeat(1_100_000)).statusCode())
        .isEqualTo(413);
  }

  @Test
  @DisplayName("上限を超えても、仕組みの失敗にせず、決まった文を示す。大きさを名乗らない要求も同じ（BR9.1）")
  void explainsTooLargeRequest() {
    var body = WebClient.multipart(List.of(padded(JPEG, 8 * 1024 * 1024)), fieldsOf("HT001"));

    var named = browser.postMultipart("/basic-info/products/new", BodyPublishers.ofByteArray(body));
    var unnamed =
        browser.postMultipart(
            "/basic-info/products/new",
            BodyPublishers.ofInputStream(() -> new ByteArrayInputStream(body)));

    for (var response : List.of(named, unnamed)) {
      assertThat(response.statusCode()).isEqualTo(413);
      assertThat(response.body()).contains("写真は 5MBまでです。");
    }
    assertThat(app.get(Catalog.class).findProduct("HT001")).isEmpty();
  }

  @Test
  @DisplayName("ログインの Cookie がない、ファイルを含む要求は、本体を読む前に断る")
  void refusesAnonymousUploadBeforeReading() throws IOException {
    try (var socket = new Socket(InetAddress.getLoopbackAddress(), app.port())) {
      socket.setSoTimeout(5_000);
      var head =
          String.join(
              "\r\n",
              "POST /basic-info/products/new HTTP/1.1",
              "Host: localhost",
              "Content-Length: 5000000",
              "Content-Type: multipart/form-data; boundary=x",
              "Cookie: bouquet_pure_csrf=x",
              "\r\n");
      // 本体は送らない。読もうとしていれば、答えは返らない。
      socket.getOutputStream().write(head.getBytes(StandardCharsets.US_ASCII));
      var answer = new byte[12];
      assertThat(socket.getInputStream().readNBytes(answer, 0, answer.length)).isEqualTo(12);
      assertThat(new String(answer, StandardCharsets.US_ASCII)).isEqualTo("HTTP/1.1 303");
    }
  }

  @Test
  @DisplayName("ファイルを含む形は、商品の登録と変更だけが受け付ける。写真は 1 つだけとする（NFR3.10）")
  void acceptsFilesOnlyForProducts() {
    assertThat(
            browser
                .postWithPhotos("/basic-info/suppliers/new", List.of(JPEG), "name", "x")
                .statusCode())
        .isEqualTo(400);
    assertThat(post("HT001", List.of(JPEG, JPEG)).statusCode()).isEqualTo(400);
    assertThat(app.get(Catalog.class).findProduct("HT001")).isEmpty();
  }

  @Test
  @DisplayName("ファイルを含む形でも、合言葉のない操作は断る（NFR3.3）")
  void requiresCsrfTokenInUpload() {
    var body = WebClient.multipart(List.of(JPEG), fieldsOf("HT001"));

    var response =
        browser.postMultipart("/basic-info/products/new", BodyPublishers.ofByteArray(body));

    assertThat(response.statusCode()).isEqualTo(403);
    assertThat(app.get(Catalog.class).findProduct("HT001")).isEmpty();
  }

  @Test
  @DisplayName("構成の行が多い商品も、写真と一緒に送れる")
  void acceptsManyLines() {
    for (var i = 0; i < 60; i++) {
      Fixtures.item(owner, "F%03d".formatted(i), 3);
    }
    var fields = new ArrayList<>(fieldsOf("HT001"));
    for (var i = 0; i < 60; i++) {
      fields.addAll(List.of("recipeItem", "F%03d".formatted(i), "recipeQuantity", "1"));
    }

    var response =
        browser.postWithPhotos(
            "/basic-info/products/new", List.of(JPEG), fields.toArray(String[]::new));

    assertThat(response.statusCode()).isEqualTo(303);
    assertThat(app.get(Catalog.class).findProduct("HT001").orElseThrow().recipe()).hasSize(61);
  }

  // ---- 誤り ----

  @Test
  @DisplayName("写真に誤りがあれば、ほかの入力を残して、選び直すことを示す（BR9.1）")
  void keepsInputsWhenPhotoIsWrong() {
    var response = post("HT001", List.of(Pictures.ascii("GIF89a これは写真ではない")));

    assertThat(response.statusCode()).isEqualTo(422);
    assertThat(response.body())
        .contains("JPEGか PNGの写真を選んでください。", "写真をもう一度選んでください。", "value=\"春のブーケ\"")
        .doesNotContain("himitsu");
  }

  @Test
  @DisplayName("写真を置けなければ、商品も保存せず、ほかの入力を残す（BR9.3、NFR9.6）")
  void keepsInputsWhenPhotoIsNotStored() throws IOException {
    var photos = directory.resolve("photos");
    var away = directory.resolve("away");
    Files.move(photos, away);
    Files.writeString(photos, "場所の代わりのファイル");
    try {
      var response = post("HT001", List.of(JPEG));

      assertThat(response.statusCode()).isEqualTo(503);
      assertThat(response.body())
          .contains("写真を保存できませんでした。ほかの入力は残っています。もう一度選んでください。", "value=\"春のブーケ\"");
      assertThat(app.get(Catalog.class).findProduct("HT001")).isEmpty();
    } finally {
      Files.delete(photos);
      Files.move(away, photos);
    }
  }

  // ---- 道具 ----

  private HttpResponse<String> post(String productCode, List<byte[]> photos) {
    return browser.postWithPhotos(
        "/basic-info/products/new", photos, fieldsOf(productCode).toArray(String[]::new));
  }

  private HttpResponse<String> change(String productCode, List<byte[]> photos, String... more) {
    var fields = new ArrayList<>(fieldsOf(productCode));
    fields.addAll(List.of("version", "1"));
    fields.addAll(List.of(more));
    return browser.postWithPhotos(
        "/basic-info/products/" + productCode + "/edit", photos, fields.toArray(String[]::new));
  }

  /** 写真を付けて登録し、写真の番号を返す。 */
  private String register(String productCode, byte[] photo) {
    assertThat(post(productCode, List.of(photo)).statusCode()).isEqualTo(303);
    return app.get(Catalog.class).findProduct(productCode).orElseThrow().photo();
  }

  private static List<String> fieldsOf(String productCode) {
    return List.of(
        "productCode",
        productCode,
        "name",
        "春のブーケ",
        "description",
        "",
        "priceIncludingTax",
        "3300",
        "recipeItem",
        "BA001",
        "recipeQuantity",
        "4");
  }

  /** 画素を変えずに、説明の所を足して、ちょうどの大きさにする。 */
  private static byte[] padded(byte[] jpeg, int size) {
    var parts = new ArrayList<byte[]>();
    parts.add(Pictures.slice(jpeg, 0, 2));
    var missing = size - jpeg.length;
    while (missing > 0) {
      var length = Math.min(missing, 60_000);
      if (missing - length > 0 && missing - length < 4) {
        length -= 4;
      }
      parts.add(Pictures.jpegSegment(0xFE, new byte[length - 4]));
      missing -= length;
    }
    parts.add(Pictures.slice(jpeg, 2, jpeg.length));
    return Pictures.concat(parts.toArray(byte[][]::new));
  }

  private static String header(HttpResponse<?> response, String name) {
    return response.headers().firstValue(name).orElse("");
  }

  private static String withoutNumber(HttpResponse<String> response) {
    return response.body().replaceAll("(?s)問い合わせ番号.*?</p>", "").replaceAll("\"[^\"]{30,}\"", "");
  }
}
