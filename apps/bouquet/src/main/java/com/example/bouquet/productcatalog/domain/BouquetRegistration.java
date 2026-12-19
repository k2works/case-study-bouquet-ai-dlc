package com.example.bouquet.productcatalog.domain;

import com.example.bouquet.shared.FieldError;
import com.example.bouquet.shared.InputText;
import com.example.bouquet.shared.WholeNumber;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 花束の登録の申し込み。届いた文字のまま受け取る。
 *
 * @param name 花束名。前後の空白を除いたもの（BR1.2）
 * @param price 税込みの価格。前後の空白を除いたもの
 * @param recipe 構成の行
 * @param listed 商品一覧に出すか
 */
public record BouquetRegistration(String name, String price, List<Line> recipe, boolean listed) {

  private static final String MATERIAL_ID = "materialId";
  private static final String QUANTITY = "quantity";

  /**
   * 構成の行の入力。
   *
   * @param materialId 選んだ花材の番号
   * @param quantity 本数
   */
  public record Line(String materialId, String quantity) {

    /** 前後の空白を除く。 */
    public Line {
      materialId = InputText.strip(materialId);
      quantity = InputText.strip(quantity);
    }
  }

  /** 前後の空白を除く。 */
  public BouquetRegistration {
    name = InputText.strip(name);
    price = InputText.strip(price);
    recipe = List.copyOf(recipe);
  }

  /** 欠けている欄を、すべて返す（BR2.1）。 */
  public List<FieldError> errors() {
    List<FieldError> errors = new ArrayList<>();
    if (name.isEmpty()) {
      errors.add(FieldError.required("name"));
    }
    if (price.isEmpty()) {
      errors.add(FieldError.required("price"));
    }
    if (recipe.isEmpty()) {
      errors.add(FieldError.required("recipe"));
    }
    for (int row = 0; row < recipe.size(); row++) {
      if (recipe.get(row).materialId().isEmpty()) {
        errors.add(FieldError.inRow(row, MATERIAL_ID, FieldError.Kind.REQUIRED));
      }
      if (recipe.get(row).quantity().isEmpty()) {
        errors.add(FieldError.inRow(row, QUANTITY, FieldError.Kind.REQUIRED));
      }
    }
    return List.copyOf(errors);
  }

  /** 入っているが、決まった形に合わない欄の名前を返す（BR1.4）。 */
  public List<String> malformedFields(Set<String> registeredMaterialIds) {
    List<String> fields = new ArrayList<>();
    if (!WholeNumber.isPositive(price)) {
      fields.add("price");
    }
    Set<String> used = new HashSet<>();
    if (!recipe.stream()
        .map(Line::materialId)
        .allMatch(id -> used.add(id) && registeredMaterialIds.contains(id))) {
      fields.add("recipe." + MATERIAL_ID);
    }
    if (!recipe.stream().map(Line::quantity).allMatch(WholeNumber::isPositive)) {
      fields.add("recipe." + QUANTITY);
    }
    return List.copyOf(fields);
  }

  /** 誤りがないときの花束。 */
  public Bouquet toBouquet(String bouquetId) {
    List<RecipeLine> lines =
        recipe.stream()
            .map(line -> new RecipeLine(line.materialId(), number(line.quantity())))
            .toList();
    return new Bouquet(bouquetId, name, number(price), lines, listed, 1);
  }

  private static int number(String text) {
    return WholeNumber.parse(text).orElseThrow();
  }
}
