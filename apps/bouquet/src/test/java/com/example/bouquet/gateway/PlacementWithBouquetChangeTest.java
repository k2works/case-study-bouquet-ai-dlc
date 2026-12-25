package com.example.bouquet.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.ordering.application.OrderChannel;
import com.example.bouquet.ordering.application.OrderCheckResult;
import com.example.bouquet.ordering.application.OrderInput;
import com.example.bouquet.ordering.application.PlacementResult;
import com.example.bouquet.ordering.application.Quote;
import com.example.bouquet.productcatalog.application.BouquetInput;
import com.example.bouquet.productcatalog.application.BouquetView;
import com.example.bouquet.productcatalog.application.CatalogSaveResult;
import java.time.OffsetDateTime;
import java.util.ArrayList;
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

/** 確定と、同じ花束の変更が同時に起きても、受注が押さえた花束の内容を写す（RD33、NFR3.17）。 */
@Tag("u4")
@DisplayName("確定と花束の変更の同時")
class PlacementWithBouquetChangeTest extends EntryTestApp {

  private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-19T09:40:00+09:00");
  private static final int CUSTOMERS = 5;

  @Test
  @DisplayName(
      "得意先 5 人の確定と、スタッフの価格と構成の変更を同時に流す。20 回とも、故障と待ちきれない誤りがなく、どの確定も placed か quoteChanged で、受注は確定が押さえた内容を写す")
  void placesOrRefusesWhileStaffChangesBouquet() throws Exception {
    String bouquetId = registerBouquet("同時に変える花束", "5");
    String materialId =
        catalog.getBouquet(bouquetId).orElseThrow().recipe().getFirst().materialId();

    for (int time = 1; time <= 20; time++) {
      BouquetView before = catalog.getBouquet(bouquetId).orElseThrow();
      OrderInput input = input(bouquetId);
      Quote quote = quoteOf(input);
      CyclicBarrier start = new CyclicBarrier(CUSTOMERS + 1);
      List<Callable<Object>> everyone = new ArrayList<>();
      for (int customer = 0; customer < CUSTOMERS; customer++) {
        String key = UUID.randomUUID().toString();
        everyone.add(() -> {
          start.await();
          return ordering.placeOrder(input, quote, key, OrderChannel.WEB, NOW);
        });
      }
      int nextPrice = before.price() + 100;
      int nextQuantity = before.recipe().getFirst().quantity() + 1;
      everyone.add(() -> {
        start.await();
        return catalog.updateBouquet(
            bouquetId,
            new BouquetInput(
                before.name(),
                Integer.toString(nextPrice),
                List.of(new BouquetInput.Line(materialId, Integer.toString(nextQuantity))),
                true),
            Integer.toString(before.version()),
            NOW);
      });

      List<Object> answers = new ArrayList<>();
      try (ExecutorService threads = Executors.newFixedThreadPool(everyone.size())) {
        for (Future<Object> answer : threads.invokeAll(everyone)) {
          answers.add(answer.get());
        }
      }

      assertThat(answers.getLast()).as("スタッフの変更").isInstanceOf(CatalogSaveResult.Saved.class);
      for (Object answer : answers.subList(0, CUSTOMERS)) {
        assertThat(answer)
            .as("%d 回目の確定", time)
            .isInstanceOfAny(PlacementResult.Placed.class, PlacementResult.QuoteChanged.class);
        if (answer instanceof PlacementResult.Placed placed) {
          assertThat(priceOf(placed.orderNumber()))
              .isEqualTo(quote.price())
              .isEqualTo(before.price());
          assertThat(quantityOf(placed.orderNumber()))
              .isEqualTo(quote.materials().getFirst().quantity());
        }
        if (answer instanceof PlacementResult.QuoteChanged changed) {
          assertThat(changed.current().price()).isEqualTo(nextPrice);
        }
      }
    }
  }

  private Quote quoteOf(OrderInput input) {
    OrderCheckResult checked = ordering.checkOrder(input, NOW);
    assertThat(checked).isInstanceOf(OrderCheckResult.Ok.class);
    return ((OrderCheckResult.Ok) checked).quote();
  }

  private int priceOf(String orderNumber) {
    return database
        .sql("SELECT price FROM orders WHERE order_number = :number")
        .param("number", orderNumber)
        .query(Integer.class)
        .single();
  }

  private int quantityOf(String orderNumber) {
    return database
        .sql("SELECT quantity FROM required_material WHERE order_number = :number")
        .param("number", orderNumber)
        .query(Integer.class)
        .single();
  }

  private static OrderInput input(String bouquetId) {
    return new OrderInput(
        bouquetId,
        "2026-12-22",
        new OrderInput.RecipientInput("見本 一郎", "架空県見本市 1-2-3", "000-0000-0000"),
        "",
        new OrderInput.CustomerInput("見本 花子", "000-0000-0001", ""));
  }
}
