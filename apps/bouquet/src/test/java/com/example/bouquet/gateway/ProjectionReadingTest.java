package com.example.bouquet.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.inventory.application.ArrivalInput;
import com.example.bouquet.inventory.application.ArrivalPlanSaveResult;
import com.example.bouquet.inventory.application.ArrivalPlanView;
import com.example.bouquet.inventory.application.Inventory;
import com.example.bouquet.inventory.application.LotInput;
import com.example.bouquet.inventory.application.ReceiptInput;
import com.example.bouquet.inventory.application.ReceiveArrivalResult;
import com.example.bouquet.inventory.application.StockSaveResult;
import com.example.bouquet.inventory.application.StockView;
import com.example.bouquet.inventoryprojection.application.InventoryProjection;
import com.example.bouquet.inventoryprojection.application.MaterialProjection;
import com.example.bouquet.inventoryprojection.application.MaterialProjection.DayFigure;
import com.example.bouquet.inventoryprojection.application.Projections;
import com.example.bouquet.productcatalog.application.MaterialView;
import com.example.bouquet.productcatalog.application.ProductCatalog;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.transaction.TransactionManager;

/** 在庫推移を読んでいる途中で「入荷した」と注文が入っても、前と後の値が混ざらないことを、本物の保存先で確かめる（RD18）。 */
@Tag("u6")
@DisplayName("在庫推移の、入荷予定も含めた読み取り")
class ProjectionReadingTest extends EntryTestApp {

  private static final int TIMES = 20;
  private static final int READERS = 3;
  private static final int RECEIPTS = 5;

  /** 在庫 40 本と、今日の予定 15 本が 5 行。移す前も、移したあとも、今日の見込みは同じになる。 */
  private static final long ALL_ARRIVED = 40 + 15L * RECEIPTS;

  private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-19T09:40:00+09:00");
  private static final LocalDate SHIPPING_DATE = LocalDate.parse("2026-12-21");

  /** 昨日の在庫 30 本、昨日のままの予定 15 本、12/21 の予定 20 本、12/21 に出荷する 5 本から計算した内容。 */
  private static final List<String> BEFORE =
      List.of(
          "見込み 30 30 45 45 45 20 20",
          "入荷 0 0 20 0 0 0 0",
          "確認待ち 15 本（2026-12-18）",
          "STOCK 2026-12-18 30 本",
          "PLANNED 2026-12-21 20 本");

  /** 昨日のままの予定 15 本を在庫に移し、12/21 の出荷が 10 本になったあとの内容。 */
  private static final List<String> AFTER =
      List.of(
          "見込み 45 45 55 55 55 20 20",
          "入荷 0 0 20 0 0 0 0",
          "STOCK 2026-12-18 45 本",
          "PLANNED 2026-12-21 20 本");

  /** ほかの人の操作を差し込む場所。 */
  private enum Place {
    AFTER_MATERIALS,
    AFTER_STOCKS,
    AFTER_ARRIVAL_PLANS
  }

  @Autowired Inventory inventory;
  @Autowired InventoryProjection projection;
  @Autowired TransactionManager transactionManager;
  @Autowired ApplicationContext context;

  @ParameterizedTest
  @EnumSource(Place.class)
  @DisplayName("どの読み取りの直後に「入荷した」と注文が入っても、すべて前の内容で計算する。差し込んだ操作は待たず、開き直すとすべて後の内容になる（NFR3.10）")
  void keepsOneMoment(Place place) {
    Prepared prepared = prepare("差し込み " + place);

    MaterialProjection during =
        of(prepared.materialId(), interrupted(place, () -> change(prepared)));

    assertThat(describe(during)).isEqualTo(BEFORE);
    assertThat(describe(of(prepared.materialId(), projection))).isEqualTo(AFTER);
  }

  @Test
  @DisplayName("最初の読み取りの前に入った「入荷した」と注文は、すべて計算に入る（NFR3.10）")
  void readsChangesBeforeFirstRead() {
    Prepared prepared = prepare("最初の読み取りの前");
    ProductCatalog changedFirst =
        new ProductCatalog(null, null) {
          @Override
          public List<MaterialView> listMaterials() {
            byOthers(() -> change(prepared));
            return catalog.listMaterials();
          }
        };

    MaterialProjection result =
        of(
            prepared.materialId(),
            Projections.transactional(changedFirst, inventory, ordering, transactionManager));

    assertThat(describe(result)).isEqualTo(AFTER);
  }

  @Test
  @DisplayName("アプリの組み立てでも、読み取り役は、ひとまとまりを受け持つものに包まれている（RD18）")
  void wrapsReaderInApplication() {
    assertThat(AopUtils.isAopProxy(context.getBean("projectionReader"))).isTrue();
  }

  @Test
  @DisplayName(
      "「入荷した」と同時に開いても、20 回とも、同じ花を 2 回数えず、数え落としもしない。1 回ごとに、続けて開く 3 人の間で、予定を 5 回在庫に移す（NFR3.10）")
  void neitherDoublesNorLosesArrival() throws Exception {
    // 4 人が全員そろうまで待つので、共通のスレッドの集まり（CPU の数で決まる）ではなく、4 本の専用の集まりで動かす
    try (ExecutorService executor = Executors.newFixedThreadPool(READERS + 1)) {
      for (int time = 0; time < TIMES; time++) {
        runOnce(executor, time);
      }
    }
  }

  private void runOnce(ExecutorService executor, int time) throws Exception {
    String materialId = registerMaterial("同時に開く花材 " + time);
    saveStock(materialId, "40");
    savePlan(
        materialId,
        Collections.nCopies(RECEIPTS, new ArrivalInput("", "2026-12-19", "15"))
            .toArray(ArrivalInput[]::new));
    AtomicBoolean receiving = new AtomicBoolean(true);
    CyclicBarrier start = new CyclicBarrier(READERS + 1);

    // 開く人は、移し終わるまで開き直し続ける。移すたびの保存が、どこかの読み取りの途中に入るようにするため
    List<CompletableFuture<List<MaterialProjection>>> readings = new ArrayList<>();
    for (int reader = 0; reader < READERS; reader++) {
      readings.add(
          CompletableFuture.supplyAsync(
              () -> {
                await(start);
                List<MaterialProjection> results = new ArrayList<>();
                do {
                  results.add(of(materialId, projection));
                } while (receiving.get());
                return results;
              },
              executor));
    }
    CompletableFuture<Void> receipts =
        CompletableFuture.runAsync(
            () -> {
              await(start);
              try {
                receiveAll(materialId);
              } finally {
                receiving.set(false);
              }
            },
            executor);
    receipts.get(30, TimeUnit.SECONDS);

    for (CompletableFuture<List<MaterialProjection>> reading : readings) {
      for (MaterialProjection result : reading.get(30, TimeUnit.SECONDS)) {
        DayFigure today = result.days().getFirst();
        assertThat(today.available()).as("%d 回目の今日の見込み", time).hasValue(ALL_ARRIVED);
        long stock =
            result.lots().stream()
                .filter(lot -> lot.source() == MaterialProjection.LotFigure.Source.STOCK)
                .mapToLong(MaterialProjection.LotFigure::quantity)
                .sum();
        assertThat(stock + today.arrival().orElseThrow())
            .as("%d 回目の在庫と今日の入荷予定", time)
            .isEqualTo(ALL_ARRIVED);
      }
    }
  }

  /** 今日の予定を、1 行ずつ、今日届いたものとして在庫に移す。版の番号は、移すたびに読み直す。 */
  private void receiveAll(String materialId) {
    for (int receipt = 0; receipt < RECEIPTS; receipt++) {
      ArrivalPlanView plan = inventory.getArrivalPlan(materialId);
      int stockVersion = inventory.getStock(materialId).orElseThrow().version();
      assertThat(
              inventory.receiveArrival(
                  new ReceiptInput(
                      materialId,
                      plan.arrivals().getFirst().arrivalId(),
                      "2026-12-19",
                      "15",
                      "no",
                      stockVersion,
                      plan.version()),
                  NOW))
          .isInstanceOf(ReceiveArrivalResult.Received.class);
    }
  }

  /** 差し込む操作の相手になる花材。 */
  private record Prepared(String materialId, String bouquetId, String arrivalId) {}

  private Prepared prepare(String name) {
    String bouquetId = registerBouquet(name, "5");
    String materialId =
        catalog.getBouquet(bouquetId).orElseThrow().recipe().getFirst().materialId();
    saveStock(materialId, "30");
    savePlan(
        materialId,
        new ArrivalInput("", "2026-12-18", "15"),
        new ArrivalInput("", "2026-12-21", "20"));
    placeOrder(bouquetId, SHIPPING_DATE, NOW);
    String arrivalId = inventory.getArrivalPlan(materialId).arrivals().getFirst().arrivalId();
    return new Prepared(materialId, bouquetId, arrivalId);
  }

  private void change(Prepared prepared) {
    receive(prepared.materialId(), prepared.arrivalId(), "2026-12-18");
    placeOrder(prepared.bouquetId(), SHIPPING_DATE, NOW);
  }

  /** 決めた読み取りのすぐあとに、ほかの人の操作を終わらせてから、次の読み取りに進む在庫推移。 */
  private InventoryProjection interrupted(Place place, Runnable others) {
    ProductCatalog materials =
        new ProductCatalog(null, null) {
          @Override
          public List<MaterialView> listMaterials() {
            return interruptAfter(place == Place.AFTER_MATERIALS, catalog::listMaterials, others);
          }
        };
    Inventory stocks =
        new Inventory(null, null, null) {
          @Override
          public List<StockView> listStocks() {
            return interruptAfter(place == Place.AFTER_STOCKS, inventory::listStocks, others);
          }

          @Override
          public List<ArrivalPlanView> listArrivalPlans() {
            return interruptAfter(
                place == Place.AFTER_ARRIVAL_PLANS, inventory::listArrivalPlans, others);
          }
        };
    return Projections.transactional(materials, stocks, ordering, transactionManager);
  }

  private static <T> T interruptAfter(boolean here, Supplier<T> read, Runnable others) {
    T found = read.get();
    if (here) {
      byOthers(others);
    }
    return found;
  }

  /** 別の流れで動かし、終わるまで進まない。操作が読み取りを待つなら、5 秒で失敗する。 */
  private static void byOthers(Runnable others) {
    CompletableFuture.runAsync(others).orTimeout(5, TimeUnit.SECONDS).join();
  }

  private static void await(CyclicBarrier start) {
    try {
      start.await(10, TimeUnit.SECONDS);
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  private static MaterialProjection of(String materialId, InventoryProjection projection) {
    return projection.getProjection(7, false, NOW).materials().stream()
        .filter(found -> found.materialId().equals(materialId))
        .findFirst()
        .orElseThrow(() -> new AssertionError("花材の在庫推移がありません"));
  }

  private static List<String> describe(MaterialProjection material) {
    List<String> lines = new ArrayList<>();
    lines.add("見込み " + row(material, day -> day.available().orElseThrow()));
    lines.add("入荷 " + row(material, day -> day.arrival().orElseThrow()));
    material
        .unconfirmedArrivals()
        .forEach(arrival ->
            lines.add("確認待ち %d 本（%s）".formatted(arrival.quantity(), arrival.expectedOn())));
    material
        .lots()
        .forEach(lot ->
            lines.add("%s %s %d 本".formatted(lot.source(), lot.arrivedOn(), lot.quantity())));
    return lines;
  }

  private static String row(MaterialProjection material, Function<DayFigure, Long> figure) {
    return material.days().stream()
        .map(day -> String.valueOf(figure.apply(day)))
        .collect(Collectors.joining(" "));
  }

  /** 昨日、昨日入荷した分を数えたことにする。 */
  private void saveStock(String materialId, String quantity) {
    assertThat(
            inventory.replaceStock(
                materialId, List.of(new LotInput("2026-12-18", quantity)), 0, NOW.minusDays(1)))
        .isInstanceOf(StockSaveResult.Saved.class);
  }

  private void savePlan(String materialId, ArrivalInput... rows) {
    assertThat(inventory.replaceArrivalPlan(materialId, List.of(rows), 0, NOW.minusDays(1)))
        .isInstanceOf(ArrivalPlanSaveResult.Saved.class);
  }

  private void receive(String materialId, String arrivalId, String arrivedOn) {
    String quantity = "15";
    assertThat(
            inventory.receiveArrival(
                new ReceiptInput(materialId, arrivalId, arrivedOn, quantity, "no", 1, 1), NOW))
        .isInstanceOf(ReceiveArrivalResult.Received.class);
  }
}
