package bouquet.catalog;

import static java.util.stream.Collectors.toMap;

import bouquet.shared.FieldError;
import bouquet.shared.FieldErrors;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/** 入れられる値の決まり（BR1.3、BR2.1 から BR2.4）。誤りは全部の項目について集める。 */
final class CatalogRules {
  private static final Pattern CODE = Pattern.compile("[A-Z0-9-]{1,20}");
  private static final String CODE_MESSAGE = "半角の英字、数字、ハイフンで、20文字までで入れてください。";
  private static final String NAME_MISSING = "名称を入れてください。";
  private static final int MAX_NAME = 50;
  private static final int MAX_CONTACT = 100;
  private static final int MAX_DESCRIPTION = 500;
  private static final int MAX_PHOTO_DESCRIPTION = 100;
  private static final int MAX_DAYS = 365;
  private static final int MAX_PURCHASE_UNIT = 10_000;
  private static final int MAX_PRICE = 1_000_000;
  private static final int MAX_QUANTITY = 999;
  private static final int MAX_RECEPTION_HOURS = 50;

  /** ハイフンは、数字の間に 1 つずつだけ置ける。 */
  private static final Pattern HYPHENATED_DIGITS = Pattern.compile("[0-9]+(-[0-9]+)*");

  private static final Pattern PHONE_DIGITS = Pattern.compile("0[0-9]{9,10}");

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

  /**
   * 単品を確かめる。
   *
   * @param supplier 選んだ仕入先。ないものを選んでいたら null
   * @param keepsSupplier 停止中の単品が、今と同じ仕入先のままか。そのときだけ、停止中の仕入先でもよい（BR8.3）
   */
  static void check(
      FieldErrors errors,
      ItemInput input,
      @Nullable SupplierRecord supplier,
      boolean keepsSupplier) {
    errors.requireText("name", input.name(), MAX_NAME, NAME_MISSING);
    if (supplier == null) {
      errors.add("supplierId", "仕入先を選んでください。");
    } else if (!supplier.isActive() && !keepsSupplier) {
      errors.add("supplierId", "この仕入先は停止中です。別の仕入先を選んでください。");
    }
    errors.requireRange("shelfLifeDays", input.shelfLifeDays(), 0, MAX_DAYS);
    errors.requireRange("leadTimeDays", input.leadTimeDays(), 0, MAX_DAYS);
    errors.requireRange("purchaseUnit", input.purchaseUnit(), 1, MAX_PURCHASE_UNIT);
  }

  /**
   * 商品を確かめる。
   *
   * @param items 構成に選んだ単品のうち、登録されているもの
   * @param savedItems 今の構成にある単品のコード。停止中でも、残したまま保存できる（BR8.6）
   * @param photoErrors 選んだ写真の誤り
   * @param hasPhoto 保存した後の商品に、写真があるか
   */
  static void check(
      FieldErrors errors,
      ProductInput input,
      List<LockedItem> items,
      Set<String> savedItems,
      List<FieldError> photoErrors,
      boolean hasPhoto) {
    errors.requireText("name", input.name(), MAX_NAME, NAME_MISSING);
    errors.limitText("description", input.description(), MAX_DESCRIPTION);
    photoErrors.forEach(error -> errors.add(error.field(), error.message()));
    var photoDescription = input.photo().description();
    if (hasPhoto) {
      errors.limitText("photoDescription", photoDescription, MAX_PHOTO_DESCRIPTION);
    } else if (!photoDescription.isEmpty() && !input.photo().isRemoved()) {
      errors.add("photoDescription", "写真を選ぶか、写真の説明を空にしてください。");
    }
    errors.requireRange("priceIncludingTax", input.priceIncludingTax(), 0, MAX_PRICE);
    checkRecipe(errors, input.recipe(), items, savedItems);
  }

  static void check(FieldErrors errors, ShopContactInput input) {
    var digits = input.phoneNumber().replace("-", "");
    if (!HYPHENATED_DIGITS.matcher(input.phoneNumber()).matches()
        || !PHONE_DIGITS.matcher(digits).matches()) {
      errors.add("phoneNumber", "電話番号は、数字 10桁か 11桁で入れてください。");
    }
    errors.requireText(
        "receptionHours", input.receptionHours(), MAX_RECEPTION_HOURS, "受付時間を入れてください。");
  }

  private static void checkRecipe(
      FieldErrors errors,
      List<ProductInput.Line> recipe,
      List<LockedItem> items,
      Set<String> savedItems) {
    if (recipe.isEmpty()) {
      errors.add("recipe", "単品を 1種類以上入れてください。");
    }
    var selected = items.stream().collect(toMap(LockedItem::itemCode, Function.identity()));
    var seen = new HashSet<String>();
    for (var i = 0; i < recipe.size(); i++) {
      var line = recipe.get(i);
      var item = selected.get(line.itemCode());
      if (item == null) {
        errors.add("recipe[%d].itemCode".formatted(i), "登録されている単品を選んでください。");
      } else if (!seen.add(line.itemCode())) {
        errors.add("recipe[%d].itemCode".formatted(i), "同じ単品は 1行にまとめてください。");
      } else if (!item.isActive() && !savedItems.contains(item.itemCode())) {
        errors.add("recipe[%d].itemCode".formatted(i), item.itemCode() + " は停止中のため、加えられません。");
      }
      errors.requireRange("recipe[%d].quantity".formatted(i), line.quantity(), 1, MAX_QUANTITY);
    }
  }
}
