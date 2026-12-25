package com.example.bouquet.screen;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.PerfPhotos;
import com.example.bouquet.PerfReport;
import com.example.bouquet.RunningApp;
import com.example.bouquet.bootstrap.PerfSeed;
import com.example.bouquet.bootstrap.StaffSeed;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.WaitUntilState;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** S5、S6、C1 と写真の速さ。ふだんの検査には入れず、bouquet:perf で動かす（U3 の NFR1.9 から NFR1.12、PD17）。 */
@DisplayName("花材、花束、写真の画面と操作の速さ")
class CatalogSpeedPerf {

  /** 1 回目は数えないので、20 回を数えるには 21 回動かす。 */
  private static final int ROUNDS = 21;

  /** 上限の写真は、1 回目を除いて 5 回数える。 */
  private static final int LARGE_ROUNDS = 6;

  private static final double REQUIRED_RATIO = 19.0 / 20;
  private static final Duration LARGE_LIMIT = Duration.ofSeconds(5);
  private static final Duration FIRST_BYTE_LIMIT = Duration.ofSeconds(1);
  private static final String PHOTO_ADDRESS = "写真のアドレス（返し始めるまで）";
  private static final Pattern PHOTO_SRC = Pattern.compile("src=\"(/bouquets/[0-9a-f-]+/photo)\"");

  @TempDir Path varDir;
  @TempDir Path photoDir;

  private final PerfReport report = new PerfReport();
  private final PerfReport largeReport = new PerfReport();
  private RunningApp app;

  @Test
  @DisplayName("写真付きの花束 50 種類のデータで、S5、S6、保存、消す、写真の確かめ、C1、写真のアドレスが決めた時間に収まる")
  void showsCatalogScreensInTime() {
    PerfSeed.insert(varDir);
    String password = StaffSeed.register(varDir, "hanako", "架空 花子");
    Path normalJpeg = photo("normal.jpg", PerfPhotos::normalJpeg);
    Path normalPng = photo("normal.png", PerfPhotos::normalPng);
    Map<String, Path> large = new LinkedHashMap<>();
    large.put("写真の確かめ（JPEG 5,000 万画素）", photo("large.jpg", PerfPhotos::largeJpeg));
    large.put(
        "写真の確かめ（プログレッシブの JPEG 1,200 万画素、上限）",
        photo("progressive.jpg", PerfPhotos::largeProgressiveJpeg));
    large.put("写真の確かめ（PNG 5,000 万画素）", photo("large.png", PerfPhotos::largePng));
    int c1Bytes;
    try (RunningApp running = RunningApp.start(varDir, RunningApp.freePort());
        Browsers browsers = Browsers.open("chrome")) {
      app = running;
      Page staff = logIn(browsers, password);
      Page other = logIn(browsers, password);
      Page customer = browsers.newPage(375);
      String material = editAddress(staff, "/staff/materials", "架空の花材 100");
      String usedMaterial = editAddress(staff, "/staff/materials", "架空の花材 1");
      String bouquet = editAddress(staff, "/staff/bouquets", "架空の花束 50");
      for (int round = 0; round < ROUNDS; round++) {
        open(staff, "S5 花材", "/staff/materials", "花材", "material-row");
        open(staff, "S6 花束", "/staff/bouquets", "花束", "bouquet-row");
        saveMaterial(staff, other, material, round);
        saveBouquet(staff, other, bouquet, normalJpeg, round);
        remove(staff, round, usedMaterial, bouquet);
        checkPhoto(staff, "写真の確かめ（JPEG 1,200 万画素、5 MB 近く）", normalJpeg);
        checkPhoto(staff, "写真の確かめ（PNG 1,200 万画素、5 MB 近く）", normalPng);
        report.measureAfterFirst(
            "C1 花束を選ぶ（写真のある花束 50 種類。写真の読み込みは含めない）",
            () -> {
              customer.navigate(
                  app.url("/"), new Page.NavigateOptions().setWaitUntil(WaitUntilState.COMMIT));
              ready(customer, "花束を選ぶ", customer.getByTestId("bouquet-order").last());
            });
      }
      String list = customer.content();
      c1Bytes = list.getBytes(StandardCharsets.UTF_8).length;
      assertThat(list).doesNotContain("data:image", "base64");
      List<String> photos = PHOTO_SRC.matcher(list).results().map(found -> found.group(1)).toList();
      assertThat(photos).hasSize(50);
      fetchPhotos(photos);
      for (Map.Entry<String, Path> photo : large.entrySet()) {
        for (int round = 0; round < LARGE_ROUNDS; round++) {
          checkPhoto(staff, largeReport, photo.getKey(), photo.getValue());
        }
      }
      report.note(
          "ブラウザー：Chrome "
              + customer.evaluate(
                  "navigator.userAgentData.brands.map(b => b.brand + ' ' + b.version).join(', ')"));
    }
    report.note(
        "データ：花材 %d 種類、花束 50 種類（すべて 5 MB 近くの写真と説明を持つ）、受注 %d 件"
            .formatted(PerfSeed.MATERIALS, PerfSeed.ORDERS));
    report.note(
        "写真：JPEG %,d バイト、PNG %,d バイト（どちらも 1,200 万画素）".formatted(size(normalJpeg), size(normalPng)));
    report.note("C1 の答えの大きさ：%.1f KB。写真の中身は入っていない".formatted(c1Bytes / 1024.0));
    long withinSecond =
        report.times().get(PHOTO_ADDRESS).stream()
            .filter(time -> time.compareTo(FIRST_BYTE_LIMIT) <= 0)
            .count();
    report.note("写真のアドレスが 1 秒以内に返し始めた回数：%d 回中 %d 回".formatted(ROUNDS - 1, withinSecond));
    report.write("catalog.md", "花材、花束、写真の画面と操作の速さ（NFR1.9、NFR1.10、NFR1.11、NFR1.12）");
    large.forEach(
        (operation, file) -> largeReport.note("%s：%,d バイト".formatted(operation, size(file))));
    largeReport.note("上限の写真は、1 回目を除いた 5 回が、5 回とも 5 秒以内であること");
    largeReport.write("photo-large.md", "上限の写真の確かめ（NFR1.11）");

    assertThat(report.times().values()).allMatch(times -> times.size() == ROUNDS - 1);
    assertThat(report.slowerThan(REQUIRED_RATIO)).isEmpty();
    assertThat(withinSecond).isGreaterThanOrEqualTo(19);
    assertThat(largeReport.times().values())
        .allMatch(times -> times.size() == LARGE_ROUNDS - 1)
        .allMatch(times -> times.stream().allMatch(time -> time.compareTo(LARGE_LIMIT) <= 0));
  }

  /** 成功、入力の誤り、先の変更の 3 つの結果を測る。先の変更は、別の画面で先に保存して起こす。 */
  private void saveMaterial(Page page, Page other, String address, int round) {
    page.navigate(app.url(address));
    page.getByTestId("material-shelf-life").fill(round % 2 == 0 ? "6" : "5");
    measure(
        "花材の保存（成功）",
        () -> {
          page.getByTestId("material-save").click();
          notice(page, "保存しました");
          ready(page, "花材", page.getByTestId("material-row").last());
        });
    page.navigate(app.url(address));
    page.getByTestId("material-shelf-life").fill("0");
    measure(
        "花材の保存（入力の誤り）",
        () -> {
          page.getByTestId("material-save").click();
          page.getByTestId("error-list").waitFor();
        });
    page.navigate(app.url(address));
    other.navigate(app.url(address));
    other.getByTestId("material-save").click();
    notice(other, "保存しました");
    measure(
        "花材の保存（先の変更）",
        () -> {
          page.getByTestId("material-save").click();
          page.getByTestId("material-conflict").waitFor();
        });
  }

  /** 花束の保存は、預かった写真を含めて測る（NFR1.9）。 */
  private void saveBouquet(Page page, Page other, String address, Path photo, int round) {
    page.navigate(app.url(address));
    page.getByTestId("bouquet-price").fill(round % 2 == 0 ? "6000" : "5500");
    choose(page, photo);
    measure(
        "花束の保存（成功、5 MB 近くの写真）",
        () -> {
          page.getByTestId("bouquet-save").click();
          notice(page, "保存しました");
          ready(page, "花束", page.getByTestId("bouquet-row").last());
        });
    page.navigate(app.url(address));
    page.getByTestId("bouquet-price").fill("0");
    measure(
        "花束の保存（入力の誤り）",
        () -> {
          page.getByTestId("bouquet-save").click();
          page.getByTestId("error-list").waitFor();
        });
    page.navigate(app.url(address));
    other.navigate(app.url(address));
    other.getByTestId("bouquet-save").click();
    notice(other, "保存しました");
    measure(
        "花束の保存（先の変更）",
        () -> {
          page.getByTestId("bouquet-save").click();
          page.getByTestId("bouquet-conflict").waitFor();
        });
  }

  /** 消せる花材、使われている花材、受注のある花束で測る（NFR1.10）。 */
  private void remove(Page page, int round, String usedMaterial, String bouquet) {
    String name = "消す花材 " + round;
    page.navigate(app.url("/staff/materials?add"));
    page.getByTestId("material-name").fill(name);
    page.getByTestId("material-shelf-life").fill("5");
    page.getByTestId("material-save").click();
    notice(page, "保存しました");
    page.navigate(app.url(editAddress(page, "/staff/materials", name)));
    measure(
        "「消す」（消せる花材。確認の窓が見えるまで）",
        () -> {
          page.getByTestId("material-remove").click();
          page.getByTestId("remove-dialog").waitFor();
        });
    measure(
        "「はい、消す」",
        () -> {
          page.getByTestId("remove-proceed").click();
          notice(page, "「" + name + "」を消しました");
        });
    page.navigate(app.url(usedMaterial));
    measure(
        "「消す」（使われている花材）",
        () -> {
          page.getByTestId("material-remove").click();
          page.getByTestId("material-blocked").waitFor();
        });
    page.navigate(app.url(bouquet));
    measure(
        "「消す」（受注のある花束）",
        () -> {
          page.getByTestId("bouquet-remove").click();
          page.getByTestId("bouquet-blocked").waitFor();
        });
  }

  private void checkPhoto(Page page, String operation, Path photo) {
    checkPhoto(page, report, operation, photo);
  }

  /** 写真を選んでから、小さな写真が見えて、次の写真を選べるようになるまで（NFR1.11）。 */
  private void checkPhoto(Page page, PerfReport into, String operation, Path photo) {
    page.navigate(app.url("/staff/bouquets?add"));
    into.measureAfterFirst(operation, () -> choose(page, photo));
  }

  private static void choose(Page page, Path photo) {
    page.getByTestId("photo-input").setInputFiles(photo);
    page.getByTestId("photo-pending").locator("img").waitFor();
    page.waitForFunction(
        "() => !document.querySelector('[data-photo-input]').disabled"
            + " && document.querySelector('[data-testid=\"photo-pending\"] img').complete");
  }

  /** 写真のアドレスを 1 枚ずつ開き、答えの頭が届くまでを測る。中身は最後まで読む。1 回目は数えない。 */
  private void fetchPhotos(List<String> photos) {
    try (HttpClient client = HttpClient.newHttpClient()) {
      readAll(head(client, photos.getLast()));
      for (int round = 1; round < ROUNDS; round++) {
        String address = photos.get(round % photos.size());
        readAll(report.measure(PHOTO_ADDRESS, () -> head(client, address)));
      }
    }
  }

  private static void readAll(HttpResponse<InputStream> response) {
    assertThat(response.statusCode()).isEqualTo(200);
    try (InputStream body = response.body()) {
      assertThat(body.readAllBytes()).hasSizeGreaterThan(1_000_000);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private HttpResponse<InputStream> head(HttpClient client, String address) {
    try {
      return client.send(
          HttpRequest.newBuilder(URI.create(app.url(address))).build(),
          HttpResponse.BodyHandlers.ofInputStream());
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(e);
    }
  }

  private void measure(String operation, Runnable action) {
    report.measureAfterFirst(operation, action);
  }

  private Page logIn(Browsers browsers, String password) {
    Page page = browsers.newPage(1280);
    page.navigate(app.url("/staff/login"));
    page.getByTestId("login-name").fill("hanako");
    page.getByTestId("login-password").fill(password);
    page.getByTestId("login-submit").click();
    page.getByTestId("order-row").last().waitFor();
    // 上限の写真を待てるように、待つ時間を延ばす。合否は測った時間で決める
    page.setDefaultTimeout(30_000);
    return page;
  }

  /** 一覧の「直す」から、開くアドレスを読む。 */
  private String editAddress(Page page, String list, String name) {
    page.navigate(app.url(list));
    return page.getByLabel("直す：" + name, new Page.GetByLabelOptions().setExact(true))
        .getAttribute("href");
  }

  private void open(Page page, String operation, String address, String heading, String last) {
    measure(
        operation,
        () -> {
          page.navigate(app.url(address));
          ready(page, heading, page.getByTestId(last).last());
        });
  }

  private static void notice(Page page, String text) {
    page.getByTestId("notice-success")
        .filter(new Locator.FilterOptions().setHasText(text))
        .waitFor();
  }

  /** 見出しと、いちばん下の中身が見え、操作できるようになるまで待つ。 */
  private static void ready(Page page, String heading, Locator last) {
    page.locator("h1", new Page.LocatorOptions().setHasText(heading)).waitFor();
    last.waitFor();
    assertThat(last.isEnabled()).isTrue();
  }

  private Path photo(String name, Supplier<byte[]> content) {
    try {
      return Files.write(photoDir.resolve(name), content.get());
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static long size(Path file) {
    try {
      return Files.size(file);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
