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
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

/** 電話の経路でも、確定がひとまとまりになり、受注が 1 件になることを、本物の保存先で確かめる（RD57、RD58）。 */
@Tag("u8")
@DisplayName("電話の受注の保存のひとまとまり")
class PhoneOrderSavingTest extends EntryTestApp {

  private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-19T09:40:00+09:00");

  @Test
  @DisplayName("必要な花材の途中で保存先が失敗したら、電話の受注も、受注番号も、必要な花材も残らない（NFR3.25）")
  void leavesNothingOnFault() {
    OrderInput input = input(registerBouquet("途中で失敗する電話の花束", "13"));
    String key = newKey();
    long orders = count("orders");
    long materials = count("required_material");
    int number = lastNumber();

    whileRejecting13(
        "required_material",
        "quantity",
        () ->
            assertThatThrownBy(() -> place(input, key))
                .isInstanceOf(DataIntegrityViolationException.class));

    assertThat(count("orders")).isEqualTo(orders);
    assertThat(count("required_material")).isEqualTo(materials);
    assertThat(lastNumber()).isEqualTo(number);
  }

  @Test
  @DisplayName("同じ印の電話の確定を 2 つ同時に送っても、受注は 1 件で、どちらも同じ受注番号を受け取り、phone で残る（NFR3.26）")
  void acceptsSameKeyOnce() throws Exception {
    OrderInput input = input(registerBouquet("同時に送る電話の花束", "5"));
    String key = newKey();
    long before = count("orders");

    List<PlacementResult.Placed> results = placeTogether(input, key, key);

    assertThat(results.get(0).orderNumber()).isEqualTo(results.get(1).orderNumber());
    assertThat(results).filteredOn(PlacementResult.Placed::resent).hasSize(1);
    assertThat(count("orders")).isEqualTo(before + 1);
    assertThat(channelOf(results.get(0).orderNumber())).isEqualTo("phone");
  }

  private List<PlacementResult.Placed> placeTogether(OrderInput input, String... keys)
      throws Exception {
    CountDownLatch start = new CountDownLatch(1);
    List<Callable<PlacementResult.Placed>> people = new ArrayList<>();
    for (String key : keys) {
      people.add(() -> {
        start.await();
        return place(input, key);
      });
    }
    List<PlacementResult.Placed> results = new ArrayList<>();
    try (ExecutorService threads = Executors.newFixedThreadPool(keys.length)) {
      List<Future<PlacementResult.Placed>> futures = new ArrayList<>();
      for (Callable<PlacementResult.Placed> person : people) {
        futures.add(threads.submit(person));
      }
      start.countDown();
      for (Future<PlacementResult.Placed> result : futures) {
        results.add(result.get());
      }
    }
    return results;
  }

  private PlacementResult.Placed place(OrderInput input, String key) {
    OrderCheckResult checked = ordering.checkOrder(input, NOW);
    assertThat(checked).isInstanceOf(OrderCheckResult.Ok.class);
    Quote quote = ((OrderCheckResult.Ok) checked).quote();
    PlacementResult result = ordering.placeOrder(input, quote, key, OrderChannel.PHONE, NOW);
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

  private long count(String table) {
    return database.sql("SELECT COUNT(*) FROM " + table).query(Long.class).single();
  }

  private int lastNumber() {
    return database
        .sql("SELECT last_number FROM order_number_counter")
        .query(Integer.class)
        .single();
  }

  private String channelOf(String orderNumber) {
    return database
        .sql("SELECT channel FROM orders WHERE order_number = :number")
        .param("number", orderNumber)
        .query(String.class)
        .single();
  }
}
