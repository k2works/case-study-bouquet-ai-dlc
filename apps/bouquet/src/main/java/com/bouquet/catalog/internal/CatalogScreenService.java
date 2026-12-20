package com.bouquet.catalog.internal;

import com.bouquet.accounts.parts.OperatorCheck;
import com.bouquet.accounts.parts.Requirement;
import com.bouquet.catalog.BouquetSnapshot;
import com.bouquet.catalog.SaleStatus;
import com.bouquet.catalog.screen.BouquetRegistration;
import com.bouquet.catalog.screen.CatalogScreen;
import com.bouquet.catalog.screen.ItemRegistration;
import com.bouquet.catalog.screen.ItemView;
import com.bouquet.shared.Entrance;
import com.bouquet.shared.Result;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/** 単品と花束の登録の決まりです（BR3.1〜BR3.3）。 */
@Service
class CatalogScreenService implements CatalogScreen {

  private final Entrance entrance;
  private final OperatorCheck operatorCheck;
  private final ProductCheck check;
  private final ItemRepository items;
  private final BouquetRepository bouquets;
  private final CatalogReader reader;

  CatalogScreenService(
      Entrance entrance,
      OperatorCheck operatorCheck,
      ProductCheck check,
      ItemRepository items,
      BouquetRepository bouquets,
      CatalogReader reader) {
    this.entrance = entrance;
    this.operatorCheck = operatorCheck;
    this.check = check;
    this.items = items;
    this.bouquets = bouquets;
    this.reader = reader;
  }

  @Override
  public Result<List<BouquetSnapshot>> onSaleBouquets() {
    return entrance.run("catalog.onSaleBouquets", () -> Result.ok(reader.onSaleBouquets()));
  }

  @Override
  public Result<List<ItemView>> items(SessionToken token) {
    return entrance.run(
        "catalog.items",
        () ->
            operatorCheck.check(
                token, Requirement.staff(Role.PURCHASER, Role.ORDER_CLERK, Role.FLORIST)),
        operator ->
            Result.ok(
                items.findAllByOrderByItemId().stream()
                    .map(CatalogScreenService::viewOf)
                    .toList()));
  }

  @Override
  public Result<ItemView> registerItem(SessionToken token, ItemRegistration registration) {
    return entrance.run(
        "catalog.registerItem",
        () -> operatorCheck.check(token, Requirement.staff(Role.PURCHASER)),
        operator -> check.item(registration).map(items::save).map(CatalogScreenService::viewOf));
  }

  @Override
  public Result<BouquetSnapshot> registerBouquet(
      SessionToken token, BouquetRegistration registration) {
    return entrance.run(
        "catalog.registerBouquet",
        () -> operatorCheck.check(token, Requirement.staff(Role.FLORIST)),
        operator -> check.bouquet(registration).map(this::save));
  }

  private BouquetSnapshot save(ProductCheck.CheckedBouquet checked) {
    Bouquet bouquet =
        Bouquet.unsaved(checked.name(), checked.price(), SaleStatus.ON_SALE, checked.composition());
    return snapshotOf(bouquets.save(bouquet), checked.knownItems());
  }

  private static BouquetSnapshot snapshotOf(Bouquet bouquet, Map<Long, Item> knownItems) {
    return new BouquetSnapshot(
        bouquet.bouquetId(),
        bouquet.name(),
        bouquet.price(),
        bouquet.saleStatus(),
        bouquet.composition().stream()
            .map(line ->
                new BouquetSnapshot.Component(
                    line.itemId(), knownItems.get(line.itemId()).name(), line.quantity()))
            .toList());
  }

  private static ItemView viewOf(Item item) {
    return new ItemView(
        item.itemId(),
        item.name(),
        item.shelfLifeDays(),
        item.purchaseUnit(),
        item.leadTimeDays(),
        item.supplierName());
  }
}
