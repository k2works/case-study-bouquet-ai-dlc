package com.bouquet.catalog.internal;

import com.bouquet.accounts.parts.Operator;
import com.bouquet.accounts.parts.OperatorCheck;
import com.bouquet.accounts.parts.Requirement;
import com.bouquet.catalog.BouquetSnapshot;
import com.bouquet.catalog.SaleStatus;
import com.bouquet.catalog.internal.ProductChanges.Change;
import com.bouquet.catalog.screen.BouquetRegistration;
import com.bouquet.catalog.screen.CatalogScreen;
import com.bouquet.catalog.screen.ItemRegistration;
import com.bouquet.catalog.screen.ItemView;
import com.bouquet.catalog.screen.ProductToChange;
import com.bouquet.shared.Entrance;
import com.bouquet.shared.InputCheck;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;

/** 単品と花束の登録、修正、販売状態の切り替えの決まりです（BR3.1〜BR3.3、BR13.1〜BR16.1）。 */
@Service
class CatalogScreenService implements CatalogScreen {

  private final Entrance entrance;
  private final OperatorCheck operatorCheck;
  private final ProductCheck check;
  private final ProductLock lock;
  private final ItemRepository items;
  private final BouquetRepository bouquets;
  private final CatalogReader reader;
  private final ProductChanges changes;

  CatalogScreenService(
      Entrance entrance,
      OperatorCheck operatorCheck,
      ProductCheck check,
      ProductLock lock,
      ItemRepository items,
      BouquetRepository bouquets,
      CatalogReader reader) {
    this.entrance = entrance;
    this.operatorCheck = operatorCheck;
    this.check = check;
    this.lock = lock;
    this.items = items;
    this.bouquets = bouquets;
    this.reader = reader;
    this.changes = new ProductChanges(entrance, operatorCheck, lock);
  }

  @Override
  public Result<List<BouquetSnapshot>> onSaleBouquets() {
    return entrance.run("catalog.onSaleBouquets", () -> Result.ok(reader.onSaleBouquets()));
  }

  @Override
  public Result<List<ItemView>> items(SessionToken token) {
    return entrance.run(
        "catalog.items",
        () -> staff(token, Role.PURCHASER, Role.ORDER_CLERK, Role.FLORIST),
        operator ->
            Result.ok(
                items.findAllByOrderByItemId().stream()
                    .map(CatalogScreenService::viewOf)
                    .toList()));
  }

  @Override
  public Result<ProductToChange<ItemView>> itemToChange(SessionToken token, String itemId) {
    return entrance.run(
        "catalog.itemToChange",
        () -> staff(token, Role.PURCHASER),
        operator ->
            found(items.findById(idIn(itemId)))
                .map(item -> new ProductToChange<>(viewOf(item), item.revision())));
  }

  @Override
  public Result<ItemView> registerItem(SessionToken token, ItemRegistration registration) {
    return changes.run(
        "catalog.registerItem",
        token,
        Role.PURCHASER,
        () -> check.item(registration, ProductCheck.NEW).map(this::save));
  }

  @Override
  public Result<ItemView> changeItem(
      SessionToken token, String itemId, String revision, ItemRegistration registration) {
    long id = idIn(itemId);
    return changes.run(
        "catalog.changeItem",
        token,
        Role.PURCHASER,
        () ->
            found(lock.item(id))
                .then(current -> unlessUpdated(current, revision))
                .then(current ->
                    check
                        .item(registration, id)
                        .map(checked -> save(checked.replacing(id, current)))));
  }

  @Override
  public Result<List<BouquetSnapshot>> bouquets(SessionToken token) {
    return entrance.run(
        "catalog.bouquets",
        () -> staff(token, Role.FLORIST),
        operator -> Result.ok(reader.allBouquets()));
  }

  @Override
  public Result<ProductToChange<BouquetSnapshot>> bouquetToChange(
      SessionToken token, String bouquetId) {
    return entrance.run(
        "catalog.bouquetToChange",
        () -> staff(token, Role.FLORIST),
        operator -> found(reader.findBouquetToChange(idIn(bouquetId))));
  }

  @Override
  public Result<BouquetSnapshot> registerBouquet(
      SessionToken token, BouquetRegistration registration) {
    return changes.run(
        "catalog.registerBouquet",
        token,
        Role.FLORIST,
        () ->
            check
                .bouquet(registration, ProductCheck.NEW)
                .map(checked -> save(checked.bouquet(), checked.usedItems())));
  }

  @Override
  public Result<BouquetSnapshot> changeBouquet(
      SessionToken token, String bouquetId, String revision, BouquetRegistration registration) {
    long id = idIn(bouquetId);
    return changes.run(
        "catalog.changeBouquet",
        token,
        Role.FLORIST,
        () ->
            found(lock.bouquet(id))
                .then(held -> unlessUpdated(held.revision(), revision))
                .then(current ->
                    check
                        .bouquet(registration, id)
                        .map(checked ->
                            save(checked.bouquet().replacing(id, current), checked.usedItems()))));
  }

  @Override
  public Result<SaleStatus> changeSaleStatus(
      SessionToken token, String bouquetId, String saleStatus) {
    long id = idIn(bouquetId);
    return changes.run(
        "catalog.changeSaleStatus",
        token,
        Role.FLORIST,
        () ->
            found(lock.bouquet(id))
                .then(held ->
                    ProductCheck.saleStatus(saleStatus)
                        .map(wanted -> saveSaleStatus(id, held.saleStatus(), wanted))));
  }

  private Result<Operator> staff(SessionToken token, Role... roles) {
    return operatorCheck.check(token, Requirement.staff(roles));
  }

  /** 送られた番号です。形が違えば、どの商品の番号でもない値になります。 */
  private static long idIn(String value) {
    return new InputCheck().id("id", value);
  }

  private static <T> Result<T> found(Optional<T> value) {
    return value.map(Result::ok).orElseGet(() -> Result.refused(RefusalReason.NOT_FOUND));
  }

  /** 画面を開いたときの更新の回数が、今と同じときだけ先へ進みます。形が違う値も、今とは違うものとして扱います（BR16.1）。 */
  private static Result<Integer> unlessUpdated(int current, String sent) {
    InputCheck check = new InputCheck();
    int revision = check.integer("revision", sent, 1, Integer.MAX_VALUE);
    return check.errors().isEmpty() && revision == current
        ? Result.ok(current)
        : Result.refused(RefusalReason.ALREADY_UPDATED);
  }

  private Change<ItemView> save(Item item) {
    ItemView saved = viewOf(items.save(item));
    return Change.ofItem(saved, saved.itemId());
  }

  private Change<BouquetSnapshot> save(Bouquet bouquet, Map<Long, Item> usedItems) {
    BouquetSnapshot saved = snapshotOf(bouquets.save(bouquet), usedItems);
    return Change.ofBouquet(saved, saved.bouquetId(), saved.saleStatus());
  }

  private Change<SaleStatus> saveSaleStatus(long bouquetId, SaleStatus now, SaleStatus wanted) {
    if (now == wanted) {
      return Change.nothing(now);
    }
    bouquets.changeSaleStatus(bouquetId, wanted);
    return Change.ofBouquet(wanted, bouquetId, wanted);
  }

  private static BouquetSnapshot snapshotOf(Bouquet bouquet, Map<Long, Item> usedItems) {
    return new BouquetSnapshot(
        bouquet.bouquetId(),
        bouquet.name(),
        bouquet.price(),
        bouquet.saleStatus(),
        bouquet.composition().stream()
            .map(line ->
                new BouquetSnapshot.Component(
                    line.itemId(), usedItems.get(line.itemId()).name(), line.quantity()))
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
