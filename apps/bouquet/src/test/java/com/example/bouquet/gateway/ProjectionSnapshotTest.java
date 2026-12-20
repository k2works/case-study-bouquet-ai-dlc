package com.example.bouquet.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.inventory.application.Inventory;
import com.example.bouquet.inventory.application.LotInput;
import com.example.bouquet.inventory.application.StockSaveResult;
import com.example.bouquet.inventory.application.StockView;
import com.example.bouquet.inventoryprojection.application.InventoryProjection;
import com.example.bouquet.inventoryprojection.application.MaterialProjection;
import com.example.bouquet.inventoryprojection.application.MaterialProjection.DayFigure;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.TransactionManager;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;

/** 在庫推移を読んでいる途中で保存が入っても、前と後の値が混ざらないことを、本物の保存先で確かめる（PD2）。 */
@Tag("u1")
@DisplayName("在庫推移の、読み取りのひとまとまり")
class ProjectionSnapshotTest extends EntryTestApp {

  private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-19T09:40:00+09:00");

  private static final LocalDate SHIPPING_DATE = LocalDate.parse("2026-12-21");

  @Autowired Inventory inventory;
  @Autowired InventoryProjection projection;
  @Autowired TransactionManager transactionManager;

  @Test
  @DisplayName("在庫を読んだ直後に、ほかの人が在庫を直し、注文も入ったら、すべて前の内容で計算する。開き直すと、すべて後の内容になる")
  void keepsOneMoment() {
    String bouquetId = registerBouquet("途中で注文する花束", "5");
    String materialId =
        catalog.getBouquet(bouquetId).orElseThrow().recipe().getFirst().materialId();
    saveStock(materialId, "30", 0);
    placeOrder(bouquetId, SHIPPING_DATE, NOW);

    MaterialProjection during =
        of(
            materialId,
            readingWith(() -> {
              saveStock(materialId, "100", 1);
              placeOrder(bouquetId, SHIPPING_DATE, NOW);
            }));
    MaterialProjection after = of(materialId, projection.getProjection(7, NOW));

    assertThat(during.days())
        .extracting(day -> day.available().orElseThrow())
        .containsExactly(30L, 30L, 25L, 25L, 25L, 25L, 25L);
    assertThat(after.days())
        .extracting(day -> day.available().orElseThrow())
        .containsExactly(100L, 100L, 90L, 90L, 90L, 90L, 90L);
    assertThat(after.days()).extracting(DayFigure::demand).startsWith(0L, 0L, 10L);
  }

  /** 在庫を読み終えて、出庫予定を読む前に、ほかの人の保存を入れる。ひとまとまりの決め方は、本物に書いてあるものを使う。 */
  private List<MaterialProjection> readingWith(Runnable savesOfOthers) {
    Inventory interrupted =
        new Inventory(null, null, null) {
          @Override
          public List<StockView> listStocks() {
            List<StockView> stocks = inventory.listStocks();
            CompletableFuture.runAsync(savesOfOthers).orTimeout(5, TimeUnit.SECONDS).join();
            return stocks;
          }
        };
    ProxyFactory factory =
        new ProxyFactory(new InventoryProjection(catalog, interrupted, ordering));
    factory.addAdvice(
        new TransactionInterceptor(transactionManager, new AnnotationTransactionAttributeSource()));
    return ((InventoryProjection) factory.getProxy()).getProjection(7, NOW);
  }

  private static MaterialProjection of(String materialId, List<MaterialProjection> projections) {
    return projections.stream()
        .filter(found -> found.materialId().equals(materialId))
        .findFirst()
        .orElseThrow(() -> new AssertionError("花材の在庫推移がありません"));
  }

  private void saveStock(String materialId, String quantity, int version) {
    assertThat(
            inventory.replaceStock(
                materialId, List.of(new LotInput("2026-12-18", quantity)), version, NOW))
        .isInstanceOf(StockSaveResult.Saved.class);
  }
}
