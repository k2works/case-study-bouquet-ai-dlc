package com.example.bouquet.gateway;

import com.example.bouquet.TestPasswords;
import com.example.bouquet.bootstrap.BouquetApplication;
import com.example.bouquet.ordering.application.OrderChannel;
import com.example.bouquet.ordering.application.OrderCheckResult;
import com.example.bouquet.ordering.application.OrderInput;
import com.example.bouquet.ordering.application.Ordering;
import com.example.bouquet.productcatalog.application.BouquetInput;
import com.example.bouquet.productcatalog.application.BouquetView;
import com.example.bouquet.productcatalog.application.CatalogSaveResult;
import com.example.bouquet.productcatalog.application.MaterialView;
import com.example.bouquet.productcatalog.application.ProductCatalog;
import com.example.bouquet.screen.Browsers;
import com.example.bouquet.shared.JapanClock;
import com.example.bouquet.shared.SecretText;
import com.example.bouquet.staffaccess.application.StaffAccess;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Page;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * 時刻を進める画面の試験の土台（RD53、[Q7]）。本物のアプリを、一時のフォルダーと空いている番号で、進められる時計で動かす。 {@link EntryTestApp} は変えず、本番の
 * jar にも何も足さない。
 */
@SpringBootTest(
    classes = {BouquetApplication.class, ClockedScreenTestApp.Clocked.class},
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
abstract class ClockedScreenTestApp {

  static final Path VAR_DIR = temporaryFolder();

  /** 受け取る側の時計。ブラウザーの時計と同じだけ進める。 */
  static final AdjustableClock CLOCK = new AdjustableClock();

  static final int WIDTH = 1280;

  @LocalServerPort int port;
  @Autowired StaffAccess staffAccess;
  @Autowired ProductCatalog catalog;
  @Autowired Ordering ordering;

  String url(String address) {
    return "http://127.0.0.1:" + port + address;
  }

  /** 受け取る側の今の日時。 */
  static OffsetDateTime now() {
    return new JapanClock(CLOCK).now();
  }

  /** 画面が持っている、ログイン中の印。なければ null。 */
  static String sessionId(Page page) {
    return page.context().cookies().stream()
        .filter(cookie -> cookie.name.equals("bouquet-staff"))
        .map(cookie -> cookie.value)
        .findFirst()
        .orElse(null);
  }

  /** 花材を登録し、その番号を返す。 */
  String registerMaterial(String name) {
    CatalogSaveResult<MaterialView> result = catalog.registerMaterial(name, "5");
    return ((CatalogSaveResult.Saved<MaterialView>) result).item().materialId();
  }

  /** 花材 1 種類でできた「出す」の花束を登録し、届け先の名前を決めて、今日から 3 日後に出荷する注文を確定する。 */
  void placeOrder(String bouquetName, String recipientName) {
    BouquetInput.Line line = new BouquetInput.Line(registerMaterial(bouquetName + "の花材"), "3");
    CatalogSaveResult<BouquetView> saved =
        catalog.registerBouquet(new BouquetInput(bouquetName, "5500", List.of(line), true));
    String bouquetId = ((CatalogSaveResult.Saved<BouquetView>) saved).item().bouquetId();
    OffsetDateTime now = now();
    OrderInput input =
        new OrderInput(
            bouquetId,
            now.toLocalDate().plusDays(4).toString(),
            new OrderInput.RecipientInput(recipientName, "架空県見本市 1-2-3", "000-0000-0000"),
            "",
            new OrderInput.CustomerInput("見本 花子", "000-0000-0001", ""));
    OrderCheckResult.Ok checked = (OrderCheckResult.Ok) ordering.checkOrder(input, now);
    ordering.placeOrder(
        input, checked.quote(), UUID.randomUUID().toString(), OrderChannel.WEB, now);
  }

  /** 新しいスタッフを登録し、そのパスワードを返す。 */
  String registerStaff(String loginName) {
    String password = TestPasswords.random(16);
    staffAccess.registerStaff(
        loginName, "架空 " + loginName, SecretText.of(password), new JapanClock(CLOCK).now());
    return password;
  }

  /** ブラウザーの時計を受け取る側の時刻にそろえた、新しい画面を開く。 */
  Page newPage(Browsers browsers) {
    BrowserContext context = browsers.newContext(WIDTH);
    // 時計はまとまりごとなので、同じまとまりのタブ（page.context().newPage()）も同じ時刻で進む
    context
        .clock()
        .install(new com.microsoft.playwright.Clock.InstallOptions().setTime(CLOCK.millis()));
    return context.newPage();
  }

  /** 開いてある画面から、S1 でログインし、S2 に移るまで待つ。 */
  void logIn(Page page, String loginName, String password) {
    page.navigate(url("/staff/login"));
    page.getByTestId("login-name").fill(loginName);
    page.getByTestId("login-password").fill(password);
    page.getByTestId("login-submit").click();
    page.waitForURL(url("/staff/orders"));
  }

  /** 新しいスタッフを登録し、時計をそろえた画面でログインして、S2 を開いた画面を返す。 */
  Page loggedIn(Browsers browsers, String prefix) {
    String loginName = prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
    String password = registerStaff(loginName);
    Page page = newPage(browsers);
    logIn(page, loginName, password);
    return page;
  }

  /** 受け取る側の時計を進め、ブラウザーの時計を同じだけ進める。進める間に来る時計は、ブラウザーの中で鳴る。 */
  static void advance(Page page, Duration duration) {
    CLOCK.advance(duration);
    page.clock().runFor(duration.toMillis());
  }

  private static Path temporaryFolder() {
    try {
      Path folder = Files.createTempDirectory(Path.of("target"), "clocked-").toAbsolutePath();
      // 記録の置き場所は起動のいちばん初めに決まるので、試験の設定ではなく、その前に渡す
      System.setProperty("bouquet.var-dir", folder.toString());
      return folder;
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /** 日本時間の時計を、進められる時計から作るものに差し替える。 */
  @TestConfiguration
  static class Clocked {

    @Bean
    @Primary
    JapanClock adjustableJapanClock() {
      return new JapanClock(CLOCK);
    }
  }
}
