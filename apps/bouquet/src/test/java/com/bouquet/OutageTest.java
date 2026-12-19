package com.bouquet;

import static org.assertj.core.api.Assertions.assertThat;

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
import org.testcontainers.DockerClientFactory;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** データベースの停止と、プログラムの入れ直しを確かめます（NFR1.3、NFR8.4、NFR8.5、NFR10.4）。 */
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
    Page confirmation =
        browser.post("/orders/confirm?bouquetId=" + bouquetId, TestShop.orderEntry(bouquetId));
    String csrfCookie = browser.cookie("XSRF-TOKEN").orElseThrow();
    List<String> order = new ArrayList<>(List.of(TestShop.orderEntry(bouquetId)));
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

  private static void assertFailsFastAndRecovers(Runnable breakDatabase, Runnable restore) {
    SessionToken staff = shop.bean(TestAccounts.class).loggedInStaff(Role.values());
    HttpBrowser browser = new HttpBrowser(shop.port()).withSession(staff);
    assertThat(browser.get("/health").body()).isEqualTo("使える");

    breakDatabase.run();
    try {
      assertWithinLimit(() -> browser.get("/"), 500, "表示できませんでした");
      assertWithinLimit(() -> browser.get("/staff/items"), 500, "表示できませんでした");
      assertWithinLimit(() -> browser.post("/staff/items", "name", "赤バラ"), 500, "保存できませんでした。");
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
