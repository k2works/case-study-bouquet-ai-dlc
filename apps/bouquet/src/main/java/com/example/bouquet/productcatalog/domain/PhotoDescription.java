package com.example.bouquet.productcatalog.domain;

import com.example.bouquet.shared.FieldError;
import com.example.bouquet.shared.InputText;
import java.util.List;

/** 写真の説明の文の決まり（BR20.3）。 */
public final class PhotoDescription {

  /** 説明の文字数の上限。 */
  public static final int LIMIT = 100;

  private static final String FIELD = FieldError.PHOTO + ".description";

  private PhotoDescription() {}

  /** 写真があるときだけ、説明を確かめる。 */
  public static List<FieldError> validate(String description, boolean hasPhoto) {
    if (!hasPhoto) {
      return List.of();
    }
    return InputRules.text(FIELD, strip(description), LIMIT).stream().toList();
  }

  /** 前後の空白（全角を含む）を除く。 */
  public static String strip(String description) {
    return InputText.strip(description);
  }
}
