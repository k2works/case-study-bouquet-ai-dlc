package com.bouquet.inventory;

import static com.bouquet.inventory.StockScenes.TODAY;
import static com.bouquet.inventory.StockScenes.empty;
import static com.bouquet.inventory.StockScenes.input;
import static com.bouquet.inventory.StockScenes.lot;
import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.inventory.screen.InventoryScreen;
import com.bouquet.inventory.screen.StockForm;
import com.bouquet.inventory.screen.StockInput;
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

/** データベースが答えないときと、プログラムを 2 つ動かしたときの、保存を確かめます（NFR8.49、NFR1.30）。 */
@Tag("u5")
class InventoryOutageTest {

  private static final Duration FAILURE_LIMIT = Duration.ofSeconds(10);

  private static PostgreSQLContainer database;
  private static RunningShop first;
  private static RunningShop second;

  private static SessionToken purchaser;
  private static long itemId;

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
    itemId = first.bean(TestShop.class).item("赤バラ");
    purchaser = first.bean(TestAccounts.class).loggedInStaff(Role.PURCHASER);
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
  void プログラムを_2_つ動かして_同じ単品へ同時に保存しても_1_件だけが通る() throws Exception {
    InventoryScreen[] programs = {
      first.bean(InventoryScreen.class), second.bean(InventoryScreen.class)
    };
    AtomicInteger turn = new AtomicInteger();

    List<Result<StockForm>> results =
        Concurrently.run(
            10,
            () ->
                programs[turn.getAndIncrement() % 2].save(
                    purchaser, String.valueOf(itemId), oneLot(0, turn.get())));

    assertThat(results).filteredOn(Result.Ok.class::isInstance).hasSize(1);
    assertThat(results)
        .filteredOn(result -> !(result instanceof Result.Ok))
        .containsOnly(Result.refused(RefusalReason.ALREADY_UPDATED));
    assertThat(count("select version from inventory.item_stock where item_id = " + itemId))
        .isEqualTo(1);
  }

  @Test
  void データベースが答えないと_保存は_10_秒以内に故障になり_何も変わらず_戻れば保存できる() {
    InventoryScreen inventory = first.bean(InventoryScreen.class);
    String id = String.valueOf(first.bean(TestShop.class).item("白バラ"));
    assertThat(inventory.save(purchaser, id, empty(0))).isInstanceOf(Result.Ok.class);
    int before = count("select version from inventory.item_stock where item_id = " + id);

    DockerClientFactory.lazyClient().pauseContainerCmd(database.getContainerId()).exec();
    try {
      long startedAt = System.nanoTime();
      Result<StockForm> result = inventory.save(purchaser, id, oneLot(before, 1));
      assertThat(Duration.ofNanos(System.nanoTime() - startedAt)).isLessThan(FAILURE_LIMIT);
      assertThat(result).isInstanceOf(Result.Failed.class);
    } finally {
      DockerClientFactory.lazyClient().unpauseContainerCmd(database.getContainerId()).exec();
    }

    assertThat(count("select version from inventory.item_stock where item_id = " + id))
        .isEqualTo(before);
    assertThat(count("select count(*) from inventory.stock_lot where item_id = " + id)).isZero();
    assertThat(inventory.save(purchaser, id, oneLot(before, 1))).isInstanceOf(Result.Ok.class);
  }

  private static StockInput oneLot(int version, int quantity) {
    return input(version, TODAY, List.of(lot("2026-12-20", String.valueOf(quantity))));
  }

  private static int count(String sql) {
    return first.bean(JdbcTemplate.class).queryForObject(sql, Integer.class);
  }
}
