package com.example.bouquet.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.bouquet.ordering.application.OrderChannel;
import com.example.bouquet.ordering.application.OrderCheckResult;
import com.example.bouquet.ordering.application.OrderInput;
import com.example.bouquet.ordering.application.PlacementResult;
import com.example.bouquet.ordering.application.Quote;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

/** 本物のアプリの組み立てで、注文の確定がひとまとまりになり、順番に進むことを確かめる（RD1、RD2）。 */
@Tag("u1")
@DisplayName("注文の確定のひとまとまり")
class OrderPlacementTest extends EntryTestApp {

  private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-19T09:40:00+09:00");

  @Test
  @DisplayName("同じ値を同時に 2 回送っても受注は 1 件で、どちらも同じ受注番号を受け取る。20 回繰り返す（NFR3.4）")
  void acceptsSameKeyOnce() throws Exception {
    OrderInput input = input(registerBouquet("同時に送る花束", "5"));
    long before = orders();

    for (int time = 1; time <= 20; time++) {
      String key = newKey();

      List<PlacementResult.Placed> results = placeTogether(input, key, key);

      assertThat(results.get(0).orderNumber()).isEqualTo(results.get(1).orderNumber());
      assertThat(results).allSatisfy(placed -> assertThat(placed.differsFromAccepted()).isFalse());
      // U4 から、あとから着いたほうに送り直しの印が付く（CT4 の placed.resent）
      assertThat(results).filteredOn(PlacementResult.Placed::resent).hasSize(1);
      assertThat(orders()).isEqualTo(before + time);
    }
  }

  @Test
  @DisplayName("5 人が同時に確定しても、全員の受注ができ、受注番号は重ならず、飛ばない（BR4.4、NFR2.2）")
  void acceptsFivePeopleTogether() throws Exception {
    OrderInput input = input(registerBouquet("5 人で送る花束", "5"));
    int before = lastNumber();

    for (int time = 1; time <= 5; time++) {
      List<PlacementResult.Placed> results =
          placeTogether(input, newKey(), newKey(), newKey(), newKey(), newKey());

      assertThat(new HashSet<>(results)).hasSize(5);
      assertThat(lastNumber()).isEqualTo(before + 5 * time);
    }
  }

  @Test
  @DisplayName("花材の途中で保存先が失敗したら、受注も番号も残らず、同じ値で送り直せる（NFR3.1）")
  void leavesNothingOnFault() {
    OrderInput input = input(registerBouquet("途中で失敗する花束", "13"));
    String key = newKey();
    long before = orders();
    int number = lastNumber();

    whileRejecting13(
        "required_material",
        "quantity",
        () ->
            assertThatThrownBy(() -> place(input, key))
                .isInstanceOf(DataIntegrityViolationException.class));

    assertThat(orders()).isEqualTo(before);
    assertThat(lastNumber()).isEqualTo(number);
    assertThat(place(input, key).orderNumber()).isEqualTo("A-%04d".formatted(number + 1));
  }

  private List<PlacementResult.Placed> placeTogether(OrderInput input, String... keys)
      throws Exception {
    CyclicBarrier start = new CyclicBarrier(keys.length);
    List<Callable<PlacementResult.Placed>> people = new ArrayList<>();
    for (String key : keys) {
      people.add(() -> {
        start.await();
        return place(input, key);
      });
    }
    List<PlacementResult.Placed> results = new ArrayList<>();
    try (ExecutorService threads = Executors.newFixedThreadPool(keys.length)) {
      for (Future<PlacementResult.Placed> result : threads.invokeAll(people)) {
        results.add(result.get());
      }
    }
    return results;
  }

  private PlacementResult.Placed place(OrderInput input, String key) {
    OrderCheckResult checked = ordering.checkOrder(input, NOW);
    assertThat(checked).isInstanceOf(OrderCheckResult.Ok.class);
    Quote quote = ((OrderCheckResult.Ok) checked).quote();
    PlacementResult result = ordering.placeOrder(input, quote, key, OrderChannel.WEB, NOW);
    assertThat(result).isInstanceOf(PlacementResult.Placed.class);
    return (PlacementResult.Placed) result;
  }

  private static OrderInput input(String bouquetId) {
    return new OrderInput(
        bouquetId,
        "2026-12-22",
        new OrderInput.RecipientInput("見本 一郎", "架空県見本市 1-2-3", "000-0000-0000"),
        "",
        new OrderInput.CustomerInput("見本 花子", "000-0000-0001", ""));
  }

  private static String newKey() {
    return UUID.randomUUID().toString();
  }

  private long orders() {
    return database.sql("SELECT COUNT(*) FROM orders").query(Long.class).single();
  }

  private int lastNumber() {
    return database
        .sql("SELECT last_number FROM order_number_counter")
        .query(Integer.class)
        .single();
  }
}
