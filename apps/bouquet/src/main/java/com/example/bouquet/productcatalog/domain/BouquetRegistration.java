package com.example.bouquet.productcatalog.domain;

import com.example.bouquet.shared.FieldError;
import com.example.bouquet.shared.InputText;
import com.example.bouquet.shared.WholeNumber;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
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

  /** 花束名の文字数の上限（BR19.1）。 */
  public static final int NAME_LIMIT = 50;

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

  /** 名前、価格、構成の誤りを、すべて返す（BR19.1 から BR19.3、BR18.4）。 */
  public List<FieldError> validate(Set<String> registeredMaterialIds) {
    List<FieldError> errors = new ArrayList<>();
    InputRules.text("name", name, NAME_LIMIT).ifPresent(errors::add);
    InputRules.positive("price", price).ifPresent(errors::add);
    if (recipe.isEmpty()) {
      errors.add(FieldError.emptyRecipe("recipe"));
    }
    Set<String> used = new HashSet<>();
    for (int row = 0; row < recipe.size(); row++) {
      Line line = recipe.get(row);
      Optional<FieldError.Kind> material =
          materialError(line.materialId(), used, registeredMaterialIds);
      if (material.isPresent()) {
        errors.add(FieldError.inRow(row, MATERIAL_ID, material.get()));
      }
      Optional<FieldError.Kind> quantity = quantityError(line.quantity());
      if (quantity.isPresent()) {
        errors.add(FieldError.inRow(row, QUANTITY, quantity.get()));
      }
    }
    return List.copyOf(errors);
  }

  private static Optional<FieldError.Kind> materialError(
      String materialId, Set<String> used, Set<String> registeredMaterialIds) {
    if (materialId.isEmpty()) {
      return Optional.of(FieldError.Kind.REQUIRED);
    }
    if (!used.add(materialId)) {
      return Optional.of(FieldError.Kind.DUPLICATE_MATERIAL);
    }
    return registeredMaterialIds.contains(materialId)
        ? Optional.empty()
        : Optional.of(FieldError.Kind.UNKNOWN_MATERIAL);
  }

  private static Optional<FieldError.Kind> quantityError(String quantity) {
    if (quantity.isEmpty()) {
      return Optional.of(FieldError.Kind.REQUIRED);
    }
    return WholeNumber.isPositive(quantity)
        ? Optional.empty()
        : Optional.of(FieldError.Kind.NOT_POSITIVE_INTEGER);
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
