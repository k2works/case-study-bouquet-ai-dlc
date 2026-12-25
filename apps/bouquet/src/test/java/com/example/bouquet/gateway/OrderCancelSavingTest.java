package com.example.bouquet.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.bouquet.ordering.application.CancelOutcome;
import com.example.bouquet.ordering.application.Demand;
import com.example.bouquet.ordering.application.OrderQuery;
import com.example.bouquet.ordering.application.OrderScope;
import com.example.bouquet.productcatalog.application.BouquetInput;
import com.example.bouquet.productcatalog.application.BouquetView;
import com.example.bouquet.productcatalog.application.CatalogSaveResult;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** 受注の取り消しを、本物の保存先（ファイルの H2）で確かめる（RD65、RD70、RD71、SC21、NFR3.29 から NFR3.31）。 */
@Tag("u9")
@DisplayName("受注の取り消しの保存")
class OrderCancelSavingTest extends EntryTestApp {

  /** 取り消す時刻。過去にして、今日以降の受注を残さない（Q18）。 */
  private final OffsetDateTime now = OffsetDateTime.parse("2005-06-10T10:00:00+09:00");

  private final LocalDate shipping = now.toLocalDate().plusDays(5);

  @Test
  @DisplayName("同じ受注を 2 つのスレッドから同時に取り消すと、取り消しは 1 つ、すでに取り消されているが 1 つで、取り消した日時は取り消した側の時刻のまま（RD70）")
  void cancelsOnceWhenTwoArriveTogether() throws Exception {
    for (int time = 0; time < 10; time++) {
      String number = placeOrder(newBouquet("5"), shipping, now);
      List<OffsetDateTime> times = List.of(now.plusSeconds(1), now.plusSeconds(2));
      CountDownLatch start = new CountDownLatch(1);
      List<Future<CancelOutcome>> answers = new ArrayList<>();
      try (ExecutorService threads = Executors.newFixedThreadPool(2)) {
        for (OffsetDateTime at : times) {
          answers.add(
              threads.submit(() -> {
                start.await();
                return ordering.cancelOrder(number, at);
              }));
        }
        start.countDown();
      }
      CancelOutcome first = answers.get(0).get();
      CancelOutcome second = answers.get(1).get();

      assertThat(List.of(first, second))
          .containsExactlyInAnyOrder(
              new CancelOutcome.Cancelled(number), new CancelOutcome.AlreadyCancelled(number));
      OffsetDateTime winner =
          first instanceof CancelOutcome.Cancelled ? times.get(0) : times.get(1);
      assertThat(row(number)).isEqualTo(new Saved("cancelled", Optional.of(winner)));
    }
  }

  @Test
  @DisplayName("取り消しが故障すると、状態は受け付けたまま、取り消した日時は空のまま（RD69）")
  void keepsOrderWhenCancelBreaks() {
    String number = placeOrder(newBouquet("5"), shipping, now);

    assertThatThrownBy(() -> whileOrderCancelBreaks(() -> ordering.cancelOrder(number, now)))
        .isInstanceOf(RuntimeException.class);

    assertThat(row(number)).isEqualTo(new Saved("accepted", Optional.empty()));
  }

  @Test
  @DisplayName("すでに取り消した受注で状態の読み直しが故障すると、故障になり、取り消した日時は前のまま（RD69）")
  void keepsCancelledAtWhenStateBreaks() {
    String number = placeOrder(newBouquet("5"), shipping, now);
    ordering.cancelOrder(number, now);

    assertThatThrownBy(
            () -> whileOrderStateBreaks(() -> ordering.cancelOrder(number, now.plusHours(1))))
        .isInstanceOf(RuntimeException.class);

    assertThat(row(number)).isEqualTo(new Saved("cancelled", Optional.of(now)));
  }

  @Test
  @DisplayName("一覧と内容を読めない間も、取り消しはできる（RD69）")
  void cancelsWhileReadingBreaks() {
    String listed = placeOrder(newBouquet("5"), shipping, now);
    String found = placeOrder(newBouquet("5"), shipping, now);

    assertThat(whileOrderListBreaks(() -> ordering.cancelOrder(listed, now)))
        .isEqualTo(new CancelOutcome.Cancelled(listed));
    assertThat(whileOrderReadingBreaks(() -> ordering.cancelOrder(found, now)))
        .isEqualTo(new CancelOutcome.Cancelled(found));
  }

  @Test
  @DisplayName("取り消した受注の花材は出庫予定から除き、一覧の件数と、花束と花材を使う受注の数には残る（BR44.1 から BR44.3、RD71、AC7.1.2）")
  void removesCancelledOrderFromDemand() {
    String material = registerMaterial("取り消しを見るバラ（赤） " + UUID.randomUUID());
    String fiveRoses = bouquetOf(material, "5");
    String threeRoses = bouquetOf(material, "3");
    String cancelled = placeOrder(fiveRoses, shipping, now);
    placeOrder(threeRoses, shipping, now);
    OrderQuery everyOrder =
        new OrderQuery(
            OrderScope.UPCOMING, Optional.empty(), Optional.of(shipping), OptionalInt.empty());
    int listedBefore = ordering.listOrders(everyOrder, now).totalCount();
    assertThat(demandOf(material)).isEqualTo(8);

    assertThat(ordering.cancelOrder(cancelled, now))
        .isEqualTo(new CancelOutcome.Cancelled(cancelled));

    assertThat(demandOf(material)).isEqualTo(3);
    assertThat(ordering.listOrders(everyOrder, now).totalCount()).isEqualTo(listedBefore);
    assertThat(ordering.countOrdersUsingBouquet(fiveRoses)).isEqualTo(1);
    assertThat(ordering.countOrdersUsingMaterial(material)).isEqualTo(2);
  }

  /** 新しい花材 1 種類でできた「出す」の花束を登録する。 */
  private String newBouquet(String quantity) {
    return registerBouquet("取り消しの花束 " + UUID.randomUUID().toString().substring(0, 8), quantity);
  }

  /** 決めた花材を決めた本数だけ使う「出す」の花束を登録する。 */
  private String bouquetOf(String materialId, String quantity) {
    CatalogSaveResult<BouquetView> result =
        catalog.registerBouquet(
            new BouquetInput(
                "取り消しの花束 " + UUID.randomUUID().toString().substring(0, 8),
                "5500",
                List.of(new BouquetInput.Line(materialId, quantity)),
                true));
    assertThat(result).isInstanceOf(CatalogSaveResult.Saved.class);
    return ((CatalogSaveResult.Saved<BouquetView>) result).item().bouquetId();
  }

  private long demandOf(String materialId) {
    return ordering.getDemand(shipping, shipping).stream()
        .filter(demand -> demand.materialId().equals(materialId))
        .mapToLong(Demand::quantity)
        .sum();
  }

  /** 表に保存した、受注の状態と取り消した日時。 */
  private Saved row(String number) {
    return database
        .sql("SELECT status, cancelled_at FROM orders WHERE order_number = :number")
        .param("number", number)
        .query((found, index) ->
            new Saved(
                found.getString("status"),
                Optional.ofNullable(found.getObject("cancelled_at", OffsetDateTime.class))))
        .single();
  }

  private record Saved(String status, Optional<OffsetDateTime> cancelledAt) {}
}
