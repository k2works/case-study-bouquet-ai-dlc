package com.example.bouquet.staffaccess.domain;

import com.example.bouquet.shared.FieldError;
import com.example.bouquet.shared.InputText;
import com.example.bouquet.shared.SecretText;
import java.util.ArrayList;
import java.util.List;

/**
 * スタッフの登録の申し込み。
 *
 * @param loginName ログイン名。前後の空白を除いたもの
 * @param displayName 画面に示す名前。前後の空白を除いたもの
 * @param password パスワード。空白も文字として扱い、除かない
 */
public record StaffRegistration(String loginName, String displayName, SecretText password) {

  /** パスワードの文字数の下限（BR8.6）。 */
  public static final int PASSWORD_MIN_LENGTH = 12;

  /** 名前の前後の空白を除く。 */
  public StaffRegistration {
    loginName = normalize(loginName);
    displayName = normalize(displayName);
  }

  /** 名前の前後の空白を除く。登録とログインで、同じ除き方を使う。 */
  public static String normalize(String name) {
    return InputText.strip(name);
  }

  /** 見つかった誤りを、すべて返す。 */
  public List<FieldError> errors() {
    List<FieldError> errors = new ArrayList<>();
    if (loginName.isEmpty()) {
      errors.add(FieldError.required("loginName"));
    }
    if (displayName.isEmpty()) {
      errors.add(FieldError.required("displayName"));
    }
    errors.addAll(passwordErrors(password));
    return List.copyOf(errors);
  }

  /** パスワードだけの誤りを返す。登録と再設定で、同じ確かめ方を使う（BR8.6、BR36.2）。 */
  public static List<FieldError> passwordErrors(SecretText password) {
    String text = password.reveal();
    if (text.isEmpty()) {
      return List.of(FieldError.required("password"));
    }
    if (text.codePointCount(0, text.length()) < PASSWORD_MIN_LENGTH) {
      return List.of(FieldError.tooShort("password", PASSWORD_MIN_LENGTH));
    }
    return List.of();
  }
}
