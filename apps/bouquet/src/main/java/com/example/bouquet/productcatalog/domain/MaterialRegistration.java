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

  /** 前後の空白を除く。 */
  public MaterialRegistration {
    name = InputText.strip(name);
    shelfLifeDays = InputText.strip(shelfLifeDays);
  }

  /** 欠けている欄を、すべて返す（BR1.1）。 */
  public List<FieldError> errors() {
    List<FieldError> errors = new ArrayList<>();
    if (name.isEmpty()) {
      errors.add(FieldError.required("name"));
    }
    if (shelfLifeDays.isEmpty()) {
      errors.add(FieldError.required("shelfLifeDays"));
    }
    return List.copyOf(errors);
  }

  /** 入っているが、決まった形に合わない欄の名前を返す（BR1.4）。 */
  public List<String> malformedFields() {
    return WholeNumber.isPositive(shelfLifeDays) ? List.of() : List.of("shelfLifeDays");
  }

  /** 誤りがないときの花材。 */
  public Material toMaterial(String materialId) {
    return new Material(materialId, name, WholeNumber.parse(shelfLifeDays).orElseThrow(), 1);
  }
}
