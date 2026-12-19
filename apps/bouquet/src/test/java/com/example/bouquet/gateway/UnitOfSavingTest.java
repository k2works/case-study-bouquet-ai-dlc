package com.example.bouquet.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.bouquet.inventory.application.Inventory;
import com.example.bouquet.inventory.application.LotInput;
import com.example.bouquet.inventory.application.StockSaveResult;
import com.example.bouquet.inventory.application.StockView;
import com.example.bouquet.productcatalog.application.BouquetInput;
import com.example.bouquet.productcatalog.application.BouquetView;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

/** 本物のアプリの組み立てで、ひとまとまりの保存（RD1、RD3）を確かめる。 */
@Tag("u1")
@DisplayName("ひとまとまりの保存")
class UnitOfSavingTest extends EntryTestApp {

  private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-19T08:50:00+09:00");

  @Autowired Inventory inventory;

  @Test
  @DisplayName("在庫の行の途中で保存先が失敗したら、前の在庫がそのまま残る（NFR3.2）")
  void keepsPreviousStockOnFault() {
    String materialId = registerMaterial("途中で失敗する花材");
    StockView before = save(materialId, 0, new LotInput("2026-12-18", "40"));

    whileRejecting13(
        "lot",
        "quantity",
        () ->
            assertThatThrownBy(() ->
                    save(
                        materialId,
                        1,
                        new LotInput("2026-12-17", "5"),
                        new LotInput("2026-12-18", "13")))
                .isInstanceOf(DataIntegrityViolationException.class));

    assertThat(inventory.getStock(materialId)).contains(before);
  }

  @Test
  @DisplayName("構成の行の途中で保存先が失敗したら、花束も残らない（NFR3.2）")
  void leavesNoBouquetOnFault() {
    String first = registerMaterial("構成 1");
    String second = registerMaterial("構成 2");
    List<BouquetInput.Line> recipe =
        List.of(new BouquetInput.Line(first, "1"), new BouquetInput.Line(second, "13"));

    whileRejecting13(
        "recipe_line",
        "quantity",
        () ->
            assertThatThrownBy(
                    () -> catalog.registerBouquet(new BouquetInput("残らない花束", "100", recipe, true)))
                .isInstanceOf(DataIntegrityViolationException.class));

    assertThat(catalog.listBouquets()).extracting(BouquetView::name).doesNotContain("残らない花束");
  }

  @Test
  @DisplayName("2 人が同時に保存すると、成功は 1 件だけで、もう 1 人は今の在庫を受け取る（NFR4.1）")
  void tellsTheSlowerPersonAboutConflict() throws Exception {
    String materialId = registerMaterial("同時に保存する花材");
    for (int version = 0; version < 5; version++) {
      List<StockSaveResult> results =
          saveTogether(materialId, version, NOW.plusMinutes(version), "10", "20");

      StockView saved =
          results.stream()
              .filter(StockSaveResult.Saved.class::isInstance)
              .map(result -> ((StockSaveResult.Saved) result).stock())
              .reduce((_, _) -> {
                throw new AssertionError("2 件とも成功しました");
              })
              .orElseThrow();
      assertThat(results)
          .contains(
              new StockSaveResult.Conflict(Optional.of(saved), Optional.of(saved.countedAt())));
      assertThat(inventory.getStock(materialId)).contains(saved);
    }
  }

  private List<StockSaveResult> saveTogether(
      String materialId, int version, OffsetDateTime now, String... quantities) throws Exception {
    CyclicBarrier start = new CyclicBarrier(quantities.length);
    List<Callable<StockSaveResult>> saves = new ArrayList<>();
    for (String quantity : quantities) {
      saves.add(() -> {
        start.await();
        return inventory.replaceStock(
            materialId, List.of(new LotInput("2026-12-18", quantity)), version, now);
      });
    }
    List<StockSaveResult> results = new ArrayList<>();
    try (ExecutorService people = Executors.newFixedThreadPool(quantities.length)) {
      for (Future<StockSaveResult> save : people.invokeAll(saves)) {
        results.add(save.get());
      }
    }
    return results;
  }

  private StockView save(String materialId, int version, LotInput... lots) {
    StockSaveResult result = inventory.replaceStock(materialId, List.of(lots), version, NOW);
    assertThat(result).isInstanceOf(StockSaveResult.Saved.class);
    return ((StockSaveResult.Saved) result).stock();
  }
}
