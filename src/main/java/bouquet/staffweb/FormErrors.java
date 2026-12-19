package bouquet.staffweb;

import bouquet.shared.FieldError;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/** フォームに示す、直すところ。欄の id は、項目の名前と同じにする。 */
public record FormErrors(List<FieldError> all) {
  static final FormErrors NONE = new FormErrors(List.of());

  private static final Map<String, String> LABELS =
      Map.ofEntries(
          Map.entry("staffId", "担当者ID"),
          Map.entry("password", "パスワード"),
          Map.entry("newPassword", "新しいパスワード"),
          Map.entry("newPasswordAgain", "もう一度"),
          Map.entry("name", "名称"),
          Map.entry("contact", "連絡先"),
          Map.entry("itemCode", "単品コード"),
          Map.entry("supplierId", "仕入先"),
          Map.entry("shelfLifeDays", "品質維持可能日数"),
          Map.entry("leadTimeDays", "発注リードタイム"),
          Map.entry("purchaseUnit", "購入単位数"),
          Map.entry("productCode", "商品コード"),
          Map.entry("description", "説明"),
          Map.entry("priceIncludingTax", "税込価格"),
          Map.entry("recipe", "構成"));
  private static final Pattern RECIPE_LINE =
      Pattern.compile("recipe\\[(\\d+)]\\.(itemCode|quantity)");

  static FormErrors of(String field, String message) {
    return new FormErrors(List.of(new FieldError(field, message)));
  }

  /** その項目の直し方。誤りがなければ null。 */
  public @Nullable String of(String field) {
    return all.stream()
        .filter(error -> error.field().equals(field))
        .map(FieldError::message)
        .findFirst()
        .orElse(null);
  }

  /** まとめに並べる文。文だけではどの欄か分からないときは、欄の名前を前に付ける。 */
  public String inSummary(FieldError error) {
    var label = labelOf(error.field());
    return error.message().contains(label) ? error.message() : label + ": " + error.message();
  }

  private static String labelOf(String field) {
    var line = RECIPE_LINE.matcher(field);
    if (line.matches()) {
      var number = Integer.parseInt(line.group(1)) + 1;
      return "構成の" + number + "行目の" + (line.group(2).equals("itemCode") ? "単品" : "本数");
    }
    return LABELS.getOrDefault(field, "");
  }

  /** まとめの見出し。 */
  public String title() {
    return all.size() + "か所を直してください";
  }
}
