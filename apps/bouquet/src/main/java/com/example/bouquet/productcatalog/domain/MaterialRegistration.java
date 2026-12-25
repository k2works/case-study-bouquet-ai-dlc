package com.example.bouquet.productcatalog.domain;

import com.example.bouquet.shared.FieldError;
import com.example.bouquet.shared.InputText;
import com.example.bouquet.shared.WholeNumber;
import java.util.ArrayList;
import java.util.List;

/**
 * 花材の登録の申し込み。届いた文字のまま受け取る。
 *
 * @param name 花材名。前後の空白を除いたもの（BR1.2）
 * @param shelfLifeDays 品質維持日数。前後の空白を除いたもの
 */
public record MaterialRegistration(String name, String shelfLifeDays) {

  /** 花材名の文字数の上限（BR18.1）。 */
  public static final int NAME_LIMIT = 50;

  /** 前後の空白を除く。 */
  public MaterialRegistration {
    name = InputText.strip(name);
    shelfLifeDays = InputText.strip(shelfLifeDays);
  }

  /** 誤りを、すべて返す。欠けている欄も含む（BR1.1、BR18.1、BR18.3、BR18.4）。 */
  public List<FieldError> validate() {
    List<FieldError> errors = new ArrayList<>();
    InputRules.text("name", name, NAME_LIMIT).ifPresent(errors::add);
    InputRules.positive("shelfLifeDays", shelfLifeDays).ifPresent(errors::add);
    return List.copyOf(errors);
  }

  /** 誤りがないときの花材。 */
  public Material toMaterial(String materialId) {
    return new Material(materialId, name, WholeNumber.parse(shelfLifeDays).orElseThrow(), 1);
  }
}
