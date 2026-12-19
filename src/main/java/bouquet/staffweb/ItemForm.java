package bouquet.staffweb;

import bouquet.catalog.ItemInput;
import bouquet.catalog.ItemRecord;
import bouquet.shared.InputNormalizer;
import org.jspecify.annotations.Nullable;

/** 単品のフォームに入れた文字。整数として読めない値も、直せるようにそのまま残す。 */
public record ItemForm(
    @Nullable String itemCode,
    @Nullable String name,
    @Nullable String supplierId,
    @Nullable String shelfLifeDays,
    @Nullable String leadTimeDays,
    @Nullable String purchaseUnit) {
  static final ItemForm EMPTY = new ItemForm("", "", "", "", "", "");

  static ItemForm of(ItemRecord item) {
    return new ItemForm(
        item.itemCode(),
        item.name(),
        item.supplierId(),
        String.valueOf(item.shelfLifeDays()),
        String.valueOf(item.leadTimeDays()),
        String.valueOf(item.purchaseUnit()));
  }

  ItemInput toInput() {
    return new ItemInput(
        InputNormalizer.text(name),
        InputNormalizer.text(supplierId),
        InputNormalizer.integer(shelfLifeDays),
        InputNormalizer.integer(leadTimeDays),
        InputNormalizer.integer(purchaseUnit));
  }
}
