package bouquet.catalog;

import bouquet.shared.JapaneseText;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** 操作の記録に残す内容の文（BR7.1）。連絡先は値を渡さず、変えたことだけを残す（BR7.3）。 */
final class EntryText {
  private EntryText() {}

  static String registered(SupplierRecord supplier) {
    return "仕入先を登録した（" + listed(valuesOf(supplier)) + "）";
  }

  static String changed(SupplierRecord before, SupplierRecord after) {
    var changes = differences(valuesOf(before), valuesOf(after));
    if (!before.contact().equals(after.contact())) {
      changes.add("連絡先を変えた");
    }
    return "仕入先を変えた（" + String.join("、", changes) + "）";
  }

  static String registered(ItemRecord item, String supplierName) {
    return "単品を登録した（" + listed(valuesOf(item, supplierName)) + "）";
  }

  static String changed(
      ItemRecord before, String supplierBefore, ItemRecord after, String supplierAfter) {
    var changes = differences(valuesOf(before, supplierBefore), valuesOf(after, supplierAfter));
    if (supplierBefore.equals(supplierAfter) && !before.supplierId().equals(after.supplierId())) {
      changes.add("仕入先を、同じ名称の別の仕入先に変えた");
    }
    return "単品を変えた（" + String.join("、", changes) + "）";
  }

  static String registered(ProductRecord product) {
    return "商品を登録した（" + listed(valuesOf(product)) + "）";
  }

  static String changed(ProductRecord before, ProductRecord after) {
    return "商品を変えた（" + String.join("、", differences(valuesOf(before), valuesOf(after))) + "）";
  }

  private static Map<String, String> valuesOf(SupplierRecord supplier) {
    return Map.of("名称", supplier.name());
  }

  private static Map<String, String> valuesOf(ItemRecord item, String supplierName) {
    var values = new LinkedHashMap<String, String>();
    values.put("名称", item.name());
    values.put("仕入先", supplierName);
    values.put("品質維持可能日数", String.valueOf(item.shelfLifeDays()));
    values.put("発注リードタイム", String.valueOf(item.leadTimeDays()));
    values.put("購入単位数", String.valueOf(item.purchaseUnit()));
    return values;
  }

  private static Map<String, String> valuesOf(ProductRecord product) {
    var values = new LinkedHashMap<String, String>();
    values.put("名称", product.name());
    values.put("説明", product.description().isEmpty() ? "なし" : product.description());
    values.put("税込価格", JapaneseText.money(product.priceIncludingTax()));
    values.put(
        "構成",
        product.recipe().stream()
            .map(line -> line.itemCode() + " " + line.quantity() + "本")
            .collect(Collectors.joining("・")));
    return values;
  }

  private static String listed(Map<String, String> values) {
    return values.entrySet().stream()
        .map(entry -> entry.getKey() + ": " + entry.getValue())
        .collect(Collectors.joining("、"));
  }

  private static List<String> differences(Map<String, String> before, Map<String, String> after) {
    var changes = new ArrayList<String>();
    before.forEach((name, value) -> {
      var newValue = after.get(name);
      if (!value.equals(newValue)) {
        changes.add(name + ": " + value + " → " + newValue);
      }
    });
    return changes;
  }
}
