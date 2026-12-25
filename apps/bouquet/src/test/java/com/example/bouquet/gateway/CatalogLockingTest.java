package com.example.bouquet.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.catalogremoval.application.CatalogRemoval;
import com.example.bouquet.catalogremoval.application.RemovalOutcome;
import com.example.bouquet.inventory.application.ArrivalInput;
import com.example.bouquet.inventory.application.ArrivalPlanSaveResult;
import com.example.bouquet.inventory.application.Inventory;
import com.example.bouquet.inventory.application.LotInput;
import com.example.bouquet.inventory.application.StockSaveResult;
import com.example.bouquet.ordering.application.OrderChannel;
import com.example.bouquet.ordering.application.OrderCheckResult;
import com.example.bouquet.ordering.application.OrderInput;
import com.example.bouquet.ordering.application.PlacementResult;
import com.example.bouquet.productcatalog.application.BouquetInput;
import com.example.bouquet.productcatalog.application.BouquetView;
import com.example.bouquet.productcatalog.application.CatalogSaveResult;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** 押さえる順番（RD23、RD24）で、在庫、入荷予定、注文の確定が、削除や花束の保存と重なっても正しく決まることを確かめる。 */
@Tag("u3")
@DisplayName("押さえる順番")
class CatalogLockingTest extends EntryTestApp {

  private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-23T10:00:00+09:00");
  private static final LocalDate SHIPPING = LocalDate.parse("2026-12-30");

  @Autowired Inventory inventory;
  @Autowired CatalogRemoval removal;
  @Autowired PlatformTransactionManager transactions;

  @Test
  @DisplayName("在庫と入荷予定の保存は、花材を押さえてから花材があるかを確かめるので、待っている間に消えた花材の行を作らない（RD24）")
  void inventoryWaitsForMaterialRow() throws Exception {
    String stockMaterial = registerMaterial(unique("在庫の途中で消える花材"));
    String planMaterial = registerMaterial(unique("入荷予定の途中で消える花材"));

    StockSaveResult stock =
        whileRemovingMaterial(
            stockMaterial,
            () ->
                inventory.replaceStock(
                    stockMaterial, List.of(new LotInput("2026-12-22", "3")), 0, NOW));
    ArrivalPlanSaveResult plan =
        whileRemovingMaterial(
            planMaterial,
            () ->
                inventory.replaceArrivalPlan(
                    planMaterial, List.of(new ArrivalInput("", "2026-12-26", "2")), 0, NOW));

    assertThat(stock).isInstanceOf(StockSaveResult.MaterialNotFound.class);
    assertThat(plan).isInstanceOf(ArrivalPlanSaveResult.MaterialNotFound.class);
    assertThat(rows("stock", stockMaterial)).isZero();
    assertThat(rows("arrival_plan", planMaterial)).isZero();
  }

  @Test
  @DisplayName("花束の保存が先なら、外す前の構成を読んだ注文は quoteChanged になり、外した花材は消せる（RD23）")
  void bouquetSavedBeforeOrder() throws Exception {
    Scene scene = new Scene();
    OrderCheckResult.Ok checked = check(scene.bouquetId);

    BouquetView saved = whileHoldingBouquet(scene.bouquetId, scene::removeExtraFromRecipe);
    PlacementResult placed = place(scene.bouquetId, checked);

    assertThat(saved.recipe()).hasSize(1);
    assertThat(placed).isInstanceOf(PlacementResult.QuoteChanged.class);
    assertThat(removal.removeMaterial(scene.extra)).isEqualTo(new RemovalOutcome.Removed());
  }

  @Test
  @DisplayName("注文が先なら、受注に花材が入り、構成から外したあとでも、その花材の削除は inUse になる（RD23）")
  void orderPlacedBeforeBouquetSaved() {
    Scene scene = new Scene();
    assertThat(place(scene.bouquetId, check(scene.bouquetId)))
        .isInstanceOf(PlacementResult.Placed.class);

    scene.removeExtraFromRecipe();

    assertThat(removal.removeMaterial(scene.extra))
        .isEqualTo(new RemovalOutcome.MaterialInUse(List.of(), 1, 0, 0));
  }

  @Test
  @DisplayName("花材を構成から外す変更の途中で、その花材を消すと、削除は変更の終わりを待ち、消せる（RD23、BR21.4）")
  void removalWaitsForBouquetUpdate() throws Exception {
    Scene scene = new Scene();

    RemovalOutcome removed =
        whileHolding(
            scene::removeExtraFromRecipe, () -> 0, () -> removal.removeMaterial(scene.extra));

    assertThat(removed).isEqualTo(new RemovalOutcome.Removed());
  }

  @Test
  @DisplayName("消えた花束の注文は notOrderable になる（RD23、CT4）")
  void refusesRemovedBouquet() {
    Scene scene = new Scene();
    OrderCheckResult.Ok checked = check(scene.bouquetId);
    assertThat(removal.removeBouquet(scene.bouquetId)).isEqualTo(new RemovalOutcome.Removed());

    assertThat(place(scene.bouquetId, checked)).isInstanceOf(PlacementResult.NotOrderable.class);
  }

  /** 花束 1 つと、構成の花材 2 つ。 */
  private final class Scene {

    private final String name = unique("重なりの花束");
    private final String kept = registerMaterial(unique("残る花材"));
    private final String extra = registerMaterial(unique("外す花材"));
    private final String bouquetId =
        saved(
                catalog.registerBouquet(
                    new BouquetInput(
                        name,
                        "5500",
                        List.of(
                            new BouquetInput.Line(kept, "3"), new BouquetInput.Line(extra, "2")),
                        true)))
            .bouquetId();

    private BouquetView removeExtraFromRecipe() {
      return saved(
          catalog.updateBouquet(
              bouquetId,
              new BouquetInput(name, "5500", List.of(new BouquetInput.Line(kept, "3")), true),
              "1",
              NOW));
    }
  }

  /** 花材の行を押さえたまま、別の処理で操作を始め、その間に花材の行を消してから、押さえを放す。 */
  private <T> T whileRemovingMaterial(String materialId, Callable<T> operation) throws Exception {
    return whileHolding(
        () -> {
          catalog.lockMaterials(List.of(materialId));
          return null;
        },
        () ->
            database
                .sql("DELETE FROM material WHERE material_id = :id")
                .param("id", materialId)
                .update(),
        operation);
  }

  /** 花束の行を押さえたまま、別の処理で操作を始め、押さえを放す。 */
  private <T> T whileHoldingBouquet(String bouquetId, Callable<T> operation) throws Exception {
    return whileHolding(() -> catalog.lockBouquet(bouquetId), () -> 0, operation);
  }

  private <T> T whileHolding(Callable<?> lock, Callable<?> beforeRelease, Callable<T> operation)
      throws Exception {
    CountDownLatch locked = new CountDownLatch(1);
    CountDownLatch started = new CountDownLatch(1);
    ExecutorService executor = Executors.newFixedThreadPool(2);
    try {
      Future<?> holder =
          executor.submit(() ->
              new TransactionTemplate(transactions)
                  .executeWithoutResult(_ -> {
                    call(lock);
                    locked.countDown();
                    await(started);
                    // もう一方が行を待つところまで進む時間を置く
                    pause();
                    call(beforeRelease);
                  }));
      locked.await(5, TimeUnit.SECONDS);
      Future<T> waiting = executor.submit(operation);
      started.countDown();
      holder.get(10, TimeUnit.SECONDS);
      return waiting.get(10, TimeUnit.SECONDS);
    } finally {
      executor.shutdownNow();
    }
  }

  private OrderCheckResult.Ok check(String bouquetId) {
    OrderCheckResult checked = ordering.checkOrder(input(bouquetId), NOW);
    assertThat(checked).isInstanceOf(OrderCheckResult.Ok.class);
    return (OrderCheckResult.Ok) checked;
  }

  private PlacementResult place(String bouquetId, OrderCheckResult.Ok checked) {
    return ordering.placeOrder(
        input(bouquetId), checked.quote(), UUID.randomUUID().toString(), OrderChannel.WEB, NOW);
  }

  private static OrderInput input(String bouquetId) {
    return new OrderInput(
        bouquetId,
        SHIPPING.plusDays(1).toString(),
        new OrderInput.RecipientInput("見本 一郎", "架空県見本市 1-2-3", "000-0000-0000"),
        "",
        new OrderInput.CustomerInput("見本 花子", "000-0000-0001", ""));
  }

  private int rows(String table, String materialId) {
    return database
        .sql("SELECT COUNT(*) FROM " + table + " WHERE material_id = :id")
        .param("id", materialId)
        .query(Integer.class)
        .single();
  }

  private static void call(Callable<?> callable) {
    try {
      callable.call();
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  private static void pause() {
    try {
      Thread.sleep(300);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }

  private static void await(CountDownLatch latch) {
    try {
      latch.await(5, TimeUnit.SECONDS);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }

  private static String unique(String name) {
    return name + " " + UUID.randomUUID().toString().substring(0, 8);
  }

  @SuppressWarnings("unchecked")
  private static <T> T saved(CatalogSaveResult<T> result) {
    assertThat(result).isInstanceOf(CatalogSaveResult.Saved.class);
    return ((CatalogSaveResult.Saved<T>) result).item();
  }
}
