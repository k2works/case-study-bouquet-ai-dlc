package com.bouquet.catalog.internal;

import com.bouquet.accounts.parts.OperatorCheck;
import com.bouquet.accounts.parts.Requirement;
import com.bouquet.catalog.BouquetSnapshot;
import com.bouquet.catalog.screen.BouquetRegistration;
import com.bouquet.catalog.screen.CatalogScreen;
import com.bouquet.catalog.screen.ItemRegistration;
import com.bouquet.catalog.screen.ItemView;
import com.bouquet.shared.Entrance;
import com.bouquet.shared.FieldReason;
import com.bouquet.shared.InputCheck;
import com.bouquet.shared.Limits;
import com.bouquet.shared.Result;
import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.springframework.stereotype.Service;

/** 単品と花束の登録の決まりです（BR3.1〜BR3.3）。 */
@Service
class CatalogScreenService implements CatalogScreen {

  private static final String ITEM_ID = "itemId";

  private final Entrance entrance;
  private final OperatorCheck operatorCheck;
  private final ItemRepository items;
  private final BouquetRepository bouquets;
  private final CatalogReader reader;

  CatalogScreenService(
      Entrance entrance,
      OperatorCheck operatorCheck,
      ItemRepository items,
      BouquetRepository bouquets,
      CatalogReader reader) {
    this.entrance = entrance;
    this.operatorCheck = operatorCheck;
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
            operatorCheck
                .check(token, Requirement.staff(Role.PURCHASER, Role.ORDER_CLERK, Role.FLORIST))
                .map(operator ->
                    items.findAllByOrderByItemId().stream()
                        .map(CatalogScreenService::viewOf)
                        .toList()));
  }

  @Override
  public Result<ItemView> registerItem(SessionToken token, ItemRegistration registration) {
    return entrance.run(
        "catalog.registerItem",
        () ->
            operatorCheck
                .check(token, Requirement.staff(Role.PURCHASER))
                .then(operator -> checkedItem(registration))
                .map(items::save)
                .map(CatalogScreenService::viewOf));
  }

  @Override
  public Result<BouquetSnapshot> registerBouquet(
      SessionToken token, BouquetRegistration registration) {
    return entrance.run(
        "catalog.registerBouquet",
        () ->
            operatorCheck
                .check(token, Requirement.staff(Role.FLORIST))
                .then(operator -> checkAndSave(registration)));
  }

  private static Result<Item> checkedItem(ItemRegistration registration) {
    InputCheck check = new InputCheck();
    String name = check.text("name", registration.name(), Limits.NAME_LENGTH);
    int shelfLifeDays =
        check.integer("shelfLifeDays", registration.shelfLifeDays(), 1, Limits.DAYS);
    int purchaseUnit =
        check.integer("purchaseUnit", registration.purchaseUnit(), 1, Limits.QUANTITY);
    int leadTimeDays = check.integer("leadTimeDays", registration.leadTimeDays(), 0, Limits.DAYS);
    String supplierName =
        check.text("supplierName", registration.supplierName(), Limits.NAME_LENGTH);
    return check.resultOf(
        () -> new Item(null, name, shelfLifeDays, purchaseUnit, leadTimeDays, supplierName));
  }

  private Result<BouquetSnapshot> checkAndSave(BouquetRegistration registration) {
    InputCheck check = new InputCheck();
    String name = check.text("name", registration.name(), Limits.NAME_LENGTH);
    int price = check.integer("price", registration.price(), 1, Limits.PRICE);
    List<BouquetComponent> composition = checkedComposition(check, registration.composition());
    Map<Long, Item> knownItems = checkedItems(check, composition);
    return check.resultOf(
        () -> snapshotOf(bouquets.save(Bouquet.onSale(name, price, composition)), knownItems));
  }

  private static List<BouquetComponent> checkedComposition(
      InputCheck check, List<BouquetRegistration.Line> lines) {
    if (lines.isEmpty()) {
      check.reject("composition", FieldReason.EMPTY);
    }
    if (lines.size() > Limits.COMPOSITION_ROWS) {
      check.reject("composition", FieldReason.TOO_LONG, String.valueOf(lines.size()));
      return List.of();
    }
    return IntStream.range(0, lines.size())
        .mapToObj(row -> {
          BouquetRegistration.Line line = lines.get(row);
          InputCheck rowCheck = check.inRow(row);
          return new BouquetComponent(
              rowCheck.id(ITEM_ID, line.itemId()),
              rowCheck.integer("quantity", line.quantity(), 1, Limits.QUANTITY));
        })
        .toList();
  }

  /** 使う単品をまとめて 1 回で読み、ない単品を指した行を誤りにします。 */
  private Map<Long, Item> checkedItems(InputCheck check, List<BouquetComponent> composition) {
    Map<Long, Item> knownItems =
        items
            .findAllByItemIdIn(
                composition.stream().map(BouquetComponent::itemId).collect(Collectors.toSet()))
            .stream()
            .collect(Collectors.toMap(Item::itemId, Function.identity()));
    for (int row = 0; row < composition.size(); row++) {
      long itemId = composition.get(row).itemId();
      if (itemId != InputCheck.NO_ID && !knownItems.containsKey(itemId)) {
        check.inRow(row).reject(ITEM_ID, FieldReason.FORMAT);
      }
    }
    return knownItems;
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
