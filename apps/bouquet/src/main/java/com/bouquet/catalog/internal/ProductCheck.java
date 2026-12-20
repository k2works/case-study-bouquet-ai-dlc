package com.bouquet.catalog.internal;

import com.bouquet.catalog.screen.BouquetRegistration;
import com.bouquet.catalog.screen.ItemRegistration;
import com.bouquet.shared.FieldReason;
import com.bouquet.shared.InputCheck;
import com.bouquet.shared.Limits;
import com.bouquet.shared.Result;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.springframework.stereotype.Component;

/** 単品と花束の欄と行の検査です（BR3.1〜BR3.3）。 */
@Component
class ProductCheck {

  private static final String NAME = "name";
  private static final String ITEM_ID = "itemId";
  private static final String COMPOSITION = "composition";

  private final ItemRepository items;

  ProductCheck(ItemRepository items) {
    this.items = items;
  }

  Result<Item> item(ItemRegistration input) {
    InputCheck check = new InputCheck();
    String name = check.text(NAME, input.name(), Limits.NAME_LENGTH);
    int shelfLifeDays = check.integer("shelfLifeDays", input.shelfLifeDays(), 1, Limits.DAYS);
    int purchaseUnit = check.integer("purchaseUnit", input.purchaseUnit(), 1, Limits.QUANTITY);
    int leadTimeDays = check.integer("leadTimeDays", input.leadTimeDays(), 0, Limits.DAYS);
    String supplierName = check.text("supplierName", input.supplierName(), Limits.NAME_LENGTH);
    return check.resultOf(
        () -> new Item(null, name, shelfLifeDays, purchaseUnit, leadTimeDays, supplierName));
  }

  Result<CheckedBouquet> bouquet(BouquetRegistration input) {
    InputCheck check = new InputCheck();
    String name = check.text(NAME, input.name(), Limits.NAME_LENGTH);
    int price = check.integer("price", input.price(), 1, Limits.PRICE);
    List<BouquetComponent> composition = composition(check, input.composition());
    Map<Long, Item> knownItems = knownItems(check, composition);
    return check.resultOf(() -> new CheckedBouquet(name, price, composition, knownItems));
  }

  private static List<BouquetComponent> composition(
      InputCheck check, List<BouquetRegistration.Line> lines) {
    if (lines.isEmpty()) {
      check.reject(COMPOSITION, FieldReason.EMPTY);
    }
    if (lines.size() > Limits.COMPOSITION_ROWS) {
      check.reject(COMPOSITION, FieldReason.TOO_LONG, String.valueOf(lines.size()));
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
  private Map<Long, Item> knownItems(InputCheck check, List<BouquetComponent> composition) {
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

  /** 検査を通った花束の内容と、使う単品です。 */
  record CheckedBouquet(
      String name, int price, List<BouquetComponent> composition, Map<Long, Item> knownItems) {}
}
