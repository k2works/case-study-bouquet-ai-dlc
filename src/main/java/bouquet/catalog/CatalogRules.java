package bouquet.catalog;

import bouquet.shared.FieldErrors;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/** 入れられる値の決まり（BR1.3、BR2.1 から BR2.4）。誤りは全部の項目について集める。 */
final class CatalogRules {
  private static final Pattern CODE = Pattern.compile("[A-Z0-9-]{1,20}");
  private static final String CODE_MESSAGE = "半角の英字、数字、ハイフンで、20文字までで入れてください。";
  private static final String NAME_MISSING = "名称を入れてください。";
  private static final int MAX_NAME = 50;
  private static final int MAX_CONTACT = 100;
  private static final int MAX_DESCRIPTION = 500;
  private static final int MAX_DAYS = 365;
  private static final int MAX_PURCHASE_UNIT = 10_000;
  private static final int MAX_PRICE = 1_000_000;
  private static final int MAX_QUANTITY = 999;

  private CatalogRules() {}

  static void checkCode(FieldErrors errors, String field, String code) {
    if (!CODE.matcher(code).matches()) {
      errors.add(field, CODE_MESSAGE);
    }
  }

  static void check(FieldErrors errors, SupplierInput input) {
    errors.requireText("name", input.name(), MAX_NAME, NAME_MISSING);
    errors.requireText("contact", input.contact(), MAX_CONTACT, "連絡先を入れてください。発注のときに使います。");
  }

  static void check(FieldErrors errors, ItemInput input, boolean supplierExists) {
    errors.requireText("name", input.name(), MAX_NAME, NAME_MISSING);
    if (!supplierExists) {
      errors.add("supplierId", "仕入先を選んでください。");
    }
    errors.requireRange("shelfLifeDays", input.shelfLifeDays(), 0, MAX_DAYS);
    errors.requireRange("leadTimeDays", input.leadTimeDays(), 0, MAX_DAYS);
    errors.requireRange("purchaseUnit", input.purchaseUnit(), 1, MAX_PURCHASE_UNIT);
  }

  static void check(FieldErrors errors, ProductInput input, Set<String> existingItems) {
    errors.requireText("name", input.name(), MAX_NAME, NAME_MISSING);
    errors.limitText("description", input.description(), MAX_DESCRIPTION);
    errors.requireRange("priceIncludingTax", input.priceIncludingTax(), 0, MAX_PRICE);
    checkRecipe(errors, input.recipe(), existingItems);
  }

  private static void checkRecipe(
      FieldErrors errors, List<ProductInput.Line> recipe, Set<String> existingItems) {
    if (recipe.isEmpty()) {
      errors.add("recipe", "単品を 1種類以上入れてください。");
    }
    var seen = new HashSet<String>();
    for (var i = 0; i < recipe.size(); i++) {
      var line = recipe.get(i);
      if (!existingItems.contains(line.itemCode())) {
        errors.add("recipe[%d].itemCode".formatted(i), "登録されている単品を選んでください。");
      } else if (!seen.add(line.itemCode())) {
        errors.add("recipe[%d].itemCode".formatted(i), "同じ単品は 1行にまとめてください。");
      }
      errors.requireRange("recipe[%d].quantity".formatted(i), line.quantity(), 1, MAX_QUANTITY);
    }
  }
}
