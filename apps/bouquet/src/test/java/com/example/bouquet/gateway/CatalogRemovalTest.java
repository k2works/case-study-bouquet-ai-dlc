package com.example.bouquet.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.bouquet.TestPhotos;
import com.example.bouquet.catalogremoval.application.CatalogRemoval;
import com.example.bouquet.catalogremoval.application.RemovalOutcome;
import com.example.bouquet.inventory.application.ArrivalInput;
import com.example.bouquet.inventory.application.Inventory;
import com.example.bouquet.inventory.application.LotInput;
import com.example.bouquet.productcatalog.application.BouquetInput;
import com.example.bouquet.productcatalog.application.BouquetView;
import com.example.bouquet.productcatalog.application.CatalogSaveResult;
import com.example.bouquet.productcatalog.application.MaterialView;
import com.example.bouquet.productcatalog.application.PhotoInput;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** 本物の保存先で、花材と花束の削除（RD25、BR21.1 から BR21.6）を確かめる。 */
@Tag("u3")
@DisplayName("花材と花束の削除")
class CatalogRemovalTest extends EntryTestApp {

  private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-23T10:00:00+09:00");

  @Autowired CatalogRemoval removal;
  @Autowired Inventory inventory;

  @Test
  @DisplayName("使われていない花材は、確かめても何も変わらず、消すと一覧からなくなる（AC1.1.4）")
  void removesUnusedMaterial() {
    String materialId = registerMaterial(unique("スイートピー"));

    assertThat(removal.checkMaterialRemoval(materialId)).isEqualTo(new RemovalOutcome.Removable());
    assertThat(materialIds()).contains(materialId);
    assertThat(removal.removeMaterial(materialId)).isEqualTo(new RemovalOutcome.Removed());
    assertThat(materialIds()).doesNotContain(materialId);
    assertThat(removal.removeMaterial(materialId)).isEqualTo(new RemovalOutcome.NotFound());
    assertThat(removal.checkMaterialRemoval(materialId)).isEqualTo(new RemovalOutcome.NotFound());
  }

  @Test
  @DisplayName("0 本の在庫と入荷予定だけの花材は消せて、その記録も一緒に消える（AC1.1.5、BR21.5）")
  void removesMaterialWithZeroStock() {
    String materialId = registerMaterial(unique("チューリップ"));
    inventory.replaceStock(materialId, List.of(new LotInput("2026-12-22", "0")), 0, NOW);

    assertThat(removal.removeMaterial(materialId)).isEqualTo(new RemovalOutcome.Removed());
    assertThat(inventory.getStock(materialId)).isEmpty();
    assertThat(rows("stock", materialId)).isZero();
  }

  @Test
  @DisplayName("構成、受注、在庫、入荷予定にある花材は消さず、花束の名前、受注の件数、残りの本数を返す（AC1.1.7、BR21.1）")
  void keepsMaterialInUse() {
    String bouquetName = unique("春のバラの花束");
    String bouquetId = registerBouquet(bouquetName, "5");
    String materialId =
        catalog.getBouquet(bouquetId).orElseThrow().recipe().getFirst().materialId();
    placeOrder(bouquetId, LocalDate.parse("2026-12-30"), NOW);
    inventory.replaceStock(materialId, List.of(new LotInput("2026-12-22", "3")), 0, NOW);
    inventory.replaceArrivalPlan(
        materialId, List.of(new ArrivalInput("", "2026-12-26", "4")), 0, NOW);

    RemovalOutcome expected = new RemovalOutcome.MaterialInUse(List.of(bouquetName), 1, 3, 4);
    assertThat(removal.checkMaterialRemoval(materialId)).isEqualTo(expected);
    assertThat(removal.removeMaterial(materialId)).isEqualTo(expected);
    assertThat(materialIds()).contains(materialId);
    assertThat(inventory.getStock(materialId)).isPresent();
  }

  @Test
  @DisplayName("受注のある花束は消さない。受注のない花束は、構成と写真と一緒に消える（AC1.3.3、BR21.2）")
  void removesBouquetOnlyWithoutOrders() {
    String ordered = registerBouquet(unique("冬の花束"), "2");
    placeOrder(ordered, LocalDate.parse("2026-12-30"), NOW);
    String material = registerMaterial(unique("写真の花束の花材"));
    BouquetView withPhoto =
        saved(
            catalog.registerBouquet(
                new BouquetInput(
                    unique("写真の花束"),
                    "5500",
                    List.of(new BouquetInput.Line(material, "1")),
                    true,
                    PhotoInput.replace(TestPhotos.jpeg(16, 16), "説明", false),
                    "")));

    assertThat(removal.checkBouquetRemoval(ordered)).isEqualTo(new RemovalOutcome.BouquetInUse(1));
    assertThat(removal.removeBouquet(ordered)).isEqualTo(new RemovalOutcome.BouquetInUse(1));
    assertThat(removal.checkBouquetRemoval(withPhoto.bouquetId()))
        .isEqualTo(new RemovalOutcome.Removable());
    assertThat(removal.removeBouquet(withPhoto.bouquetId()))
        .isEqualTo(new RemovalOutcome.Removed());
    assertThat(catalog.getBouquet(withPhoto.bouquetId())).isEmpty();
    assertThat(rows("recipe_line", "bouquet_id", withPhoto.bouquetId())).isZero();
    assertThat(rows("bouquet_photo", "bouquet_id", withPhoto.bouquetId())).isZero();
    assertThat(removal.removeBouquet(withPhoto.bouquetId()))
        .isEqualTo(new RemovalOutcome.NotFound());
    assertThat(removal.removeMaterial(material)).isEqualTo(new RemovalOutcome.Removed());
  }

  @Test
  @DisplayName("窓を開いている間に使われるようになった花材は、消さずに inUse を返す（BR21.3）")
  void checksAgainWhenRemoving() {
    String materialId = registerMaterial(unique("あとで使われる花材"));
    assertThat(removal.checkMaterialRemoval(materialId)).isEqualTo(new RemovalOutcome.Removable());
    String bouquetName = unique("あとから作る花束");
    catalog.registerBouquet(
        new BouquetInput(
            bouquetName, "100", List.of(new BouquetInput.Line(materialId, "1")), true));

    assertThat(removal.removeMaterial(materialId))
        .isEqualTo(new RemovalOutcome.MaterialInUse(List.of(bouquetName), 0, 0, 0));
  }

  @Test
  @DisplayName("消したあとに花束の構成に入れようとすると unknownMaterial、在庫は materialNotFound になる（CT3）")
  void laterOperationsSeeRemovedMaterial() {
    String materialId = registerMaterial(unique("消したあとの花材"));
    removal.removeMaterial(materialId);

    assertThat(
            catalog.registerBouquet(
                new BouquetInput(
                    unique("消した花材の花束"),
                    "100",
                    List.of(new BouquetInput.Line(materialId, "1")),
                    true)))
        .isInstanceOf(CatalogSaveResult.InvalidInput.class);
    assertThat(inventory.replaceStock(materialId, List.of(new LotInput("2026-12-22", "1")), 0, NOW))
        .isInstanceOf(
            com.example.bouquet.inventory.application.StockSaveResult.MaterialNotFound.class);
    assertThat(rows("stock", materialId)).isZero();
  }

  @Test
  @DisplayName("在庫を消したあと、入荷予定を消したあと、花材の行を消す前に失敗すると、何も変わらない（RD25）")
  void changesNothingOnFault() {
    String materialId = registerMaterial(unique("消す途中で失敗する花材"));
    inventory.replaceStock(materialId, List.of(new LotInput("2026-12-22", "0")), 0, NOW);
    inventory.replaceArrivalPlan(materialId, List.of(), 0, NOW);

    // 在庫を消したあと、入荷予定を消すところで失敗する
    assertThatThrownBy(
            () -> whileMissing("planned_arrival", () -> removal.removeMaterial(materialId)))
        .isInstanceOf(RuntimeException.class);
    assertUnchanged(materialId);
    // 在庫と入荷予定を消したあと、花材の行を消すところで失敗する
    assertThatThrownBy(() -> keepReferenced(materialId)).isInstanceOf(RuntimeException.class);
    assertUnchanged(materialId);
  }

  private void assertUnchanged(String materialId) {
    assertThat(rows("stock", materialId)).isOne();
    assertThat(rows("arrival_plan", materialId)).isOne();
    assertThat(materialIds()).contains(materialId);
  }

  /** 花材の行を指す行を試験の表に置き、花材の行を消すところで保存先に断らせる。 */
  private void keepReferenced(String materialId) {
    database
        .sql(
            "CREATE TABLE IF NOT EXISTS keep_material (material_id VARCHAR REFERENCES material (material_id))")
        .update();
    database.sql("INSERT INTO keep_material VALUES (:id)").param("id", materialId).update();
    try {
      removal.removeMaterial(materialId);
    } finally {
      database.sql("DELETE FROM keep_material").update();
    }
  }

  private List<String> materialIds() {
    return catalog.listMaterials().stream().map(MaterialView::materialId).toList();
  }

  private int rows(String table, String materialId) {
    return rows(table, "material_id", materialId);
  }

  private int rows(String table, String column, String id) {
    return database
        .sql("SELECT COUNT(*) FROM " + table + " WHERE " + column + " = :id")
        .param("id", id)
        .query(Integer.class)
        .single();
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
