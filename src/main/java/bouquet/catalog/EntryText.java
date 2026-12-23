package bouquet.catalog;

import bouquet.shared.JapaneseText;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/** 操作の記録に残す内容の文（BR7.1）。連絡先と電話番号は値を渡さず、変えたことだけを残す（BR7.3）。 */
final class EntryText {
  private EntryText() {}

  static String stopped(CatalogKind kind, String name) {
    return kind.label() + "を停止した（名称: " + name + "）";
  }

  static String resumed(CatalogKind kind, String name) {
    return kind.label() + "の停止を解除した（名称: " + name + "）";
  }

  /** 削除した後も、何を消したか分かるように、名称を残す（BR12.5）。 */
  static String deleted(CatalogKind kind, String name) {
    return kind.label() + "を削除した（名称: " + name + "）";
  }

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
    var content = new StringBuilder(listed(valuesOf(product)));
    if (product.photo() != null) {
      content.append("、写真を付けた、写真の説明: ").append(photoDescriptionOf(product));
    }
    return "商品を登録した（" + content + "）";
  }

  static String changed(ProductRecord before, ProductRecord after) {
    var changes = differences(valuesOf(before), valuesOf(after));
    if (!Objects.equals(before.photo(), after.photo())) {
      changes.add(before.photo() == null ? "写真を付けた" : after.photo() == null ? "写真を外した" : "写真を変えた");
    }
    // 写真を外すと説明も空になる。外したことだけで分かるため、重ねて残さない。
    if (after.photo() != null && !photoDescriptionOf(before).equals(photoDescriptionOf(after))) {
      changes.add("写真の説明: " + photoDescriptionOf(before) + " → " + photoDescriptionOf(after));
    }
    return "商品を変えた（" + String.join("、", changes) + "）";
  }

  private static String photoDescriptionOf(ProductRecord product) {
    return Objects.requireNonNullElse(product.photoDescription(), "なし");
  }

  static String registered(ShopContact contact) {
    return "店の連絡先を登録した（受付時間: " + contact.receptionHours() + "）";
  }

  static String changed(ShopContact before, ShopContact after) {
    var changes =
        differences(
            Map.of("受付時間", before.receptionHours()), Map.of("受付時間", after.receptionHours()));
    if (!before.phoneNumber().equals(after.phoneNumber())) {
      changes.add("電話番号を変えた");
    }
    return "店の連絡先を変えた（" + String.join("、", changes) + "）";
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
