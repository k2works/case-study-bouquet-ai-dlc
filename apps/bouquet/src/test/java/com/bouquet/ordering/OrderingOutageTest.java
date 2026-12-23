package com.bouquet.ordering;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.ordering.screen.OrderDetail;
import com.bouquet.ordering.screen.OrderEntry;
import com.bouquet.ordering.screen.OrderNumber;
import com.bouquet.ordering.screen.OrderingScreen;
import com.bouquet.ordering.screen.PlacedOrder;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import com.bouquet.testing.Concurrently;
import com.bouquet.testing.RunningShop;
import com.bouquet.testing.TestAccounts;
import com.bouquet.testing.TestPostgres;
import com.bouquet.testing.TestShop;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * データベースが答えないときと、プログラムを 2 つ動かしたときの、確定と取り消しを確かめます（NFR8.37、NFR1.23）。
 *
 * <p>受注の内容は、日付が動かない前提で、決まった今日（実行日）から求めた届け日で注文します。
 */
@Tag("u4")
class OrderingOutageTest {

  private static final Duration FAILURE_LIMIT = Duration.ofSeconds(10);

  private static PostgreSQLContainer database;
  private static RunningShop first;
  private static RunningShop second;

  private static SessionToken customer;
  private static SessionToken clerk;
  private static long bouquetId;

  @BeforeAll
  static void 同じデータベースにつないだプログラムを_2_つ動かす() throws IOException {
    int port;
    try (ServerSocket free = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
      port = free.getLocalPort();
    }
    database = TestPostgres.createOnPort(port);
    database.start();
    first = new RunningShop(database);
    second = new RunningShop(database);
    bouquetId = first.bean(TestShop.class).bouquet("記念日のバラ", 5000);
    customer = first.bean(TestAccounts.class).loggedInCustomer("例 太郎", "outage@example.com");
    clerk = first.bean(TestAccounts.class).loggedInStaff(Role.ORDER_CLERK);
  }

  @AfterAll
  static void 止める() {
    for (RunningShop shop : new RunningShop[] {second, first}) {
      if (shop != null) {
        shop.close();
      }
    }
    if (database != null) {
      database.stop();
    }
  }

  @Test
  void プログラムを_2_つ動かして_同じ番号の確定を同時に送っても_受注は_1_件だけである() throws Exception {
    String key = keyFrom(first);
    OrderingScreen[] programs = {
      first.bean(OrderingScreen.class), second.bean(OrderingScreen.class)
    };
    AtomicInteger turn = new AtomicInteger();

    List<Result<PlacedOrder>> results =
        Concurrently.run(
            10, () -> programs[turn.getAndIncrement() % 2].placeWebOrder(customer, key, entry()));

    assertThat(results).allMatch(result -> result instanceof Result.Ok<PlacedOrder>);
    assertThat(
            results.stream()
                .map(result -> ((Result.Ok<PlacedOrder>) result).value().orderNumber())
                .distinct())
        .hasSize(1);
    assertThat(
            results.stream()
                .filter(result -> ((Result.Ok<PlacedOrder>) result).value().created())
                .count())
        .isEqualTo(1);
    assertThat(
            count(
                "select count(*) from ordering.customer_order where submission_key = '"
                    + key
                    + "'"))
        .isEqualTo(1);
  }

  @Test
  void プログラムを_2_つ動かして_同時に取り消しても_成功は_1_回だけである() throws Exception {
    OrderNumber number = place();
    OrderingScreen[] programs = {
      first.bean(OrderingScreen.class), second.bean(OrderingScreen.class)
    };
    AtomicInteger turn = new AtomicInteger();

    List<Result<OrderDetail>> results =
        Concurrently.run(10, () -> programs[turn.getAndIncrement() % 2].cancelOrder(clerk, number));

    assertThat(results).filteredOn(result -> result instanceof Result.Ok<OrderDetail>).hasSize(1);
    assertThat(results)
        .filteredOn(result -> !(result instanceof Result.Ok<OrderDetail>))
        .containsOnly(Result.refused(RefusalReason.ALREADY_UPDATED));
  }

  @Test
  void データベースが答えないと_確定と取り消しは_10_秒以内に故障になり_何も変わらない() {
    OrderNumber existing = place();
    String key = keyFrom(first);
    OrderingScreen ordering = first.bean(OrderingScreen.class);
    int before = count("select count(*) from ordering.customer_order");

    DockerClientFactory.lazyClient().pauseContainerCmd(database.getContainerId()).exec();
    try {
      assertFailedWithinLimit(() -> ordering.placeWebOrder(customer, key, entry()));
      assertFailedWithinLimit(() -> ordering.cancelOrder(clerk, existing));
    } finally {
      DockerClientFactory.lazyClient().unpauseContainerCmd(database.getContainerId()).exec();
    }

    assertThat(count("select count(*) from ordering.customer_order")).isEqualTo(before);
    assertThat(
            count(
                "select count(*) from ordering.customer_order where status = 'CANCELLED'"
                    + " and order_number = "
                    + existing.value()))
        .isZero();
    // 戻れば、同じ番号で確定できる
    assertThat(ordering.placeWebOrder(customer, key, entry())).isInstanceOf(Result.Ok.class);
  }

  private static void assertFailedWithinLimit(java.util.function.Supplier<Result<?>> action) {
    long startedAt = System.nanoTime();
    Result<?> result = action.get();
    assertThat(Duration.ofNanos(System.nanoTime() - startedAt)).isLessThan(FAILURE_LIMIT);
    assertThat(result).isInstanceOf(Result.Failed.class);
  }

  private static OrderNumber place() {
    OrderingScreen ordering = first.bean(OrderingScreen.class);
    return ((Result.Ok<PlacedOrder>) ordering.placeWebOrder(customer, keyFrom(first), entry()))
        .value()
        .orderNumber();
  }

  private static String keyFrom(RunningShop shop) {
    return ((Result.Ok<com.bouquet.ordering.screen.SubmissionKey>)
            shop.bean(OrderingScreen.class).issueSubmissionKey(customer))
        .value()
        .value();
  }

  private static OrderEntry entry() {
    String deliveryDate =
        first.bean(com.bouquet.shared.JapanClock.class).now().toLocalDate().plusDays(30).toString();
    return new OrderEntry(
        String.valueOf(bouquetId), deliveryDate, "例 花子", "東京都例区例町 1-2-3", "000-0000-0002", null);
  }

  private static int count(String sql) {
    return first.bean(JdbcTemplate.class).queryForObject(sql, Integer.class);
  }
}
