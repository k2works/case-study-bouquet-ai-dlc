package com.bouquet;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.accounts.screen.Credentials;
import com.bouquet.shared.JapanClock;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import com.bouquet.testing.HttpBrowser;
import com.bouquet.testing.HttpBrowser.Page;
import com.bouquet.testing.RunningShop;
import com.bouquet.testing.TestAccounts;
import com.bouquet.testing.TestPostgres;
import com.bouquet.testing.TestShop;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** データベースの停止と、プログラムの入れ直しを確かめます（NFR1.3、NFR8.4、NFR8.5、NFR10.4、U2 の NFR1.9、NFR8.8、NFR8.12）。 */
@Tag("u1")
class OutageTest {

  private static final Duration FAILURE_LIMIT = Duration.ofSeconds(10);
  private static final Duration RECOVERY_LIMIT = Duration.ofSeconds(30);

  private static PostgreSQLContainer database;
  private static RunningShop shop;

  @BeforeAll
  static void 決まったポートのデータベースとアプリを動かす() throws IOException {
    int port;
    try (ServerSocket free = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
      port = free.getLocalPort();
    }
    database = TestPostgres.createOnPort(port);
    database.start();
    shop = new RunningShop(database);
  }

  @AfterAll
  static void 止める() {
    if (shop != null) {
      shop.close();
    }
    if (database != null) {
      database.stop();
    }
  }

  @Test
  void データベースを止めても_10_秒以内に失敗の画面が出て_戻すと_30_秒以内に使える() {
    assertFailsFastAndRecovers(
        () -> DockerClientFactory.lazyClient().stopContainerCmd(database.getContainerId()).exec(),
        () -> DockerClientFactory.lazyClient().startContainerCmd(database.getContainerId()).exec());
  }

  @Test
  void データベースが一時停止しても_10_秒以内に失敗の画面が出て_戻すと_30_秒以内に使える() {
    assertFailsFastAndRecovers(
        () -> DockerClientFactory.lazyClient().pauseContainerCmd(database.getContainerId()).exec(),
        () ->
            DockerClientFactory.lazyClient().unpauseContainerCmd(database.getContainerId()).exec());
  }

  @Test
  void プログラムを入れ直しても_ログインと注文の途中が続く() {
    long bouquetId = shop.bean(TestShop.class).bouquet("記念日のバラ", 5000);
    SessionToken token =
        shop.bean(TestAccounts.class).loggedInCustomer("例 太郎", "restart@example.com");
    HttpBrowser browser = new HttpBrowser(shop.port()).withSession(token);
    // この試験の画面は実際の時計で動くので、届け日は今日からの日数で決める
    String[] entry = TestShop.orderEntry(bouquetId);
    entry[3] = new JapanClock().now().toLocalDate().plusDays(30).toString();
    Page confirmation = browser.post("/orders/confirm?bouquetId=" + bouquetId, entry);
    String csrfCookie = browser.cookie("XSRF-TOKEN").orElseThrow();
    List<String> order = new ArrayList<>(List.of(entry));
    order.addAll(List.of("submissionKey", confirmation.field("submissionKey")));
    order.addAll(List.of(HttpBrowser.CSRF_FIELD, browser.csrf()));

    shop.close();
    shop = new RunningShop(database);

    HttpBrowser sameBrowser =
        new HttpBrowser(shop.port()).withSession(token).withCookie("XSRF-TOKEN", csrfCookie);
    Page placed = sameBrowser.postRaw("/orders", HttpBrowser.form(order.toArray(String[]::new)));
    assertThat(placed.location()).startsWith("/orders/0");
    assertThat(sameBrowser.get(placed.location()).body()).contains("ご注文を受け付けました");
  }

  @Test
  @Tag("u2")
  void データベースが答えないと_ログインと延長とログアウトは_10_秒以内に故障になり_状態は変わらない() {
    Credentials taro = shop.bean(TestAccounts.class).customer("例 太郎", "tomaru@example.com");
    HttpBrowser browser = new HttpBrowser(shop.port());
    login(browser, taro);
    browser.get("/");
    String account = taro.email();

    DockerClientFactory.lazyClient().pauseContainerCmd(database.getContainerId()).exec();
    try {
      assertWithinLimit(
          () -> browser.post("/login", "email", account, "password", taro.password()),
          500,
          "保存できませんでした。もう一度お試しください。");
      assertWithinLimit(() -> browser.get("/session"), 500, "unreadable");
      assertWithinLimit(() -> browser.post("/session/extend"), 500, "unreadable");
      assertWithinLimit(() -> browser.post("/logout"), 500, "ログアウトできませんでした。もう一度お試しください。");
    } finally {
      DockerClientFactory.lazyClient().unpauseContainerCmd(database.getContainerId()).exec();
    }

    long restoredAt = System.nanoTime();
    while (browser.get("/session").status() != 200) {
      assertThat(Duration.ofNanos(System.nanoTime() - restoredAt)).isLessThan(RECOVERY_LIMIT);
      pause();
    }
    assertThat(browser.post("/logout").location()).isEqualTo("/?notice=logged-out");
  }

  @Test
  @Tag("u2")
  void プログラムを入れ直しても_停止と期限が続く() {
    TestAccounts accounts = shop.bean(TestAccounts.class);
    Credentials taro = accounts.customer("例 太郎", "teishi@example.com");
    SessionToken token = accounts.loggedInCustomer("例 次郎", "kigen@example.com");
    fail(shop, taro, 5);

    shop.close();
    shop = new RunningShop(database);

    assertThat(login(new HttpBrowser(shop.port()), taro).body()).contains("ログインを止めています");
    assertThat(new HttpBrowser(shop.port()).withSession(token).get("/session").status())
        .isEqualTo(200);
    // 期限は、プログラムではなくデータベースの日時で決まる
    shop.bean(JdbcTemplate.class)
        .update("update accounts.login_session set last_activity_at = now() - interval '2 hours'");
    assertThat(new HttpBrowser(shop.port()).withSession(token).get("/session").body())
        .isEqualTo("expired");
  }

  @Test
  @Tag("u2")
  void プログラムを_2_つ動かしても_合わせて_5_回で止まる() {
    Credentials taro = shop.bean(TestAccounts.class).customer("例 太郎", "futatsu@example.com");

    try (RunningShop second = new RunningShop(database)) {
      assertThat(fail(shop, taro, 3).body()).contains("メールアドレスまたはパスワードが違います。");
      assertThat(fail(second, taro, 2).body()).contains("ログインを止めています");
      assertThat(login(new HttpBrowser(shop.port()), taro).body()).contains("ログインを止めています");
    }
  }

  /** 決まった回数だけ失敗し、最後の画面を返します。 */
  private static Page fail(RunningShop target, Credentials credentials, int times) {
    HttpBrowser browser = new HttpBrowser(target.port());
    Page page = null;
    for (int i = 0; i < times; i++) {
      page = login(browser, new Credentials(credentials.email(), "chigau-aikotoba"));
    }
    return page;
  }

  private static Page login(HttpBrowser browser, Credentials credentials) {
    return browser.post("/login", "email", credentials.email(), "password", credentials.password());
  }

  private static void assertFailsFastAndRecovers(Runnable breakDatabase, Runnable restore) {
    SessionToken staff = shop.bean(TestAccounts.class).loggedInStaff(Role.values());
    HttpBrowser browser = new HttpBrowser(shop.port()).withSession(staff);
    assertThat(browser.get("/health").body()).isEqualTo("使える");

    breakDatabase.run();
    try {
      assertWithinLimit(() -> browser.get("/"), 500, "表示できませんでした");
      assertWithinLimit(() -> browser.get("/staff/items"), 500, "表示できませんでした");
      assertWithinLimit(() -> browser.post("/staff/items", "name", "赤バラ"), 500, "保存できませんでした。");
      // 商品の修正と切り替え（U3 の NFR8.23）。入力は残り、一覧は読み直さない
      assertWithinLimit(
          () -> browser.post("/staff/items/1", "name", "残る単品", "revision", "1"), 500, "残る単品");
      String[] change = {
        "name", "残る花束", "saleStatus", "ON_SALE", "revision", "1", "choices", "1 赤バラ"
      };
      assertWithinLimit(() -> browser.post("/staff/bouquets/1", change), 500, "残る花束");
      assertWithinLimit(
          () -> browser.post("/staff/bouquets/1/sale-status", "saleStatus", "STOPPED"),
          500,
          "花束の一覧を開く");
      assertWithinLimit(() -> browser.get("/health"), 503, "使えない");
    } finally {
      restore.run();
    }

    long restoredAt = System.nanoTime();
    while (browser.get("/").status() != 200 || browser.get("/staff/items").status() != 200) {
      assertThat(Duration.ofNanos(System.nanoTime() - restoredAt)).isLessThan(RECOVERY_LIMIT);
      pause();
    }
    assertThat(Duration.ofNanos(System.nanoTime() - restoredAt)).isLessThan(RECOVERY_LIMIT);
  }

  private static void assertWithinLimit(
      java.util.function.Supplier<Page> open, int status, String text) {
    long startedAt = System.nanoTime();
    Page page = open.get();
    assertThat(Duration.ofNanos(System.nanoTime() - startedAt)).isLessThan(FAILURE_LIMIT);
    assertThat(page.status()).isEqualTo(status);
    assertThat(page.body()).contains(text);
  }

  private static void pause() {
    try {
      TimeUnit.MILLISECONDS.sleep(200);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(e);
    }
  }
}
