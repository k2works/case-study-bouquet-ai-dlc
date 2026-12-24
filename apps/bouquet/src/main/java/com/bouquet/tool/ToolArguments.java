package com.bouquet.tool;

import com.bouquet.shared.InputCheck;
import com.bouquet.shared.Limits;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 操作に渡された引数です。名前で値を引きます。値は、画面にもログにも出しません。 */
final class ToolArguments {

  private static final String EMAIL = "email";

  private final Map<String, String> values = new HashMap<>();

  /** 引数の数は、呼ぶ側が確かめてから渡します。 */
  ToolArguments(List<String> names, String[] given) {
    for (int i = 0; i < names.size(); i++) {
      values.put(names.get(i), given[i]);
    }
  }

  /** 値を返します。渡されなかった（空の）ときは、空の文字です。 */
  String value(String name) {
    return values.getOrDefault(name, "");
  }

  /** 引数 email を、必須の 1 行の文章として調べ、前後の空白を除いて返します。誤りは check に足します。 */
  String email(InputCheck check) {
    return check.text(EMAIL, value(EMAIL), Limits.EMAIL_LENGTH);
  }

  @Override
  public String toString() {
    return "ToolArguments[***]";
  }
}
