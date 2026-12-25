package com.example.bouquet.catalogremoval.application;

import com.example.bouquet.inventory.application.Inventory;
import com.example.bouquet.inventory.application.RemainingView;
import com.example.bouquet.ordering.application.Ordering;
import com.example.bouquet.productcatalog.application.ProductCatalog;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 花材と花束を消す（RD25、BR21）。画面が削除するのは、この部品を通すときだけ。
 *
 * <p>削除は 1 つのひとまとまりで行い、商品、在庫、注文の部品の操作は、すべてこのひとまとまりに加わる。
 */
@Service
public class CatalogRemoval {

  private final ProductCatalog catalog;
  private final Inventory inventory;
  private final Ordering ordering;

  /** 尋ねる相手の部品を受け取る。 */
  public CatalogRemoval(ProductCatalog catalog, Inventory inventory, Ordering ordering) {
    this.catalog = catalog;
    this.inventory = inventory;
    this.ordering = ordering;
  }

  /** 花材を消せるかだけを確かめる。行を押さえず、何も変えない（BR21.3）。 */
  @Transactional(readOnly = true)
  public RemovalOutcome checkMaterialRemoval(String materialId) {
    if (!catalog.hasMaterial(materialId)) {
      return new RemovalOutcome.NotFound();
    }
    RemovalOutcome.MaterialInUse usage = materialUsage(materialId);
    return usage.inUse() ? usage : new RemovalOutcome.Removable();
  }

  /** 花束を消せるかだけを確かめる。行を押さえず、何も変えない（BR21.3）。 */
  @Transactional(readOnly = true)
  public RemovalOutcome checkBouquetRemoval(String bouquetId) {
    if (catalog.getBouquet(bouquetId).isEmpty()) {
      return new RemovalOutcome.NotFound();
    }
    int orders = ordering.countOrdersUsingBouquet(bouquetId);
    return orders > 0 ? new RemovalOutcome.BouquetInUse(orders) : new RemovalOutcome.Removable();
  }

  /** 花材を押さえてから確かめ直し、使われていなければ、0 本の在庫と入荷予定と一緒に消す（BR21.1、BR21.4、BR21.5）。 */
  @Transactional
  public RemovalOutcome removeMaterial(String materialId) {
    if (catalog.lockMaterials(List.of(materialId)).isEmpty()) {
      return new RemovalOutcome.NotFound();
    }
    RemovalOutcome.MaterialInUse usage = materialUsage(materialId);
    if (usage.inUse()) {
      return usage;
    }
    // 押さえた順に、在庫、入荷予定を消す。残りがあれば、確かめたあとに入ったもの
    RemainingView remaining = inventory.clearMaterial(materialId);
    if (remaining.stockQuantity() > 0 || remaining.arrivalQuantity() > 0) {
      return new RemovalOutcome.MaterialInUse(
          List.of(), 0, remaining.stockQuantity(), remaining.arrivalQuantity());
    }
    catalog.deleteMaterial(materialId);
    return new RemovalOutcome.Removed();
  }

  /** 花束を押さえてから受注を数え、なければ構成と写真と一緒に消す（BR21.2、BR21.4）。 */
  @Transactional
  public RemovalOutcome removeBouquet(String bouquetId) {
    if (catalog.lockBouquet(bouquetId).isEmpty()) {
      return new RemovalOutcome.NotFound();
    }
    int orders = ordering.countOrdersUsingBouquet(bouquetId);
    if (orders > 0) {
      return new RemovalOutcome.BouquetInUse(orders);
    }
    catalog.deleteBouquet(bouquetId);
    return new RemovalOutcome.Removed();
  }

  private RemovalOutcome.MaterialInUse materialUsage(String materialId) {
    RemainingView remaining = inventory.getRemaining(materialId);
    return new RemovalOutcome.MaterialInUse(
        catalog.findBouquetsUsingMaterial(materialId),
        ordering.countOrdersUsingMaterial(materialId),
        remaining.stockQuantity(),
        remaining.arrivalQuantity());
  }
}
