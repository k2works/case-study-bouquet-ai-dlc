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
    if (password.reveal().isEmpty()) {
      errors.add(FieldError.required("password"));
    } else if (passwordLength() < PASSWORD_MIN_LENGTH) {
      errors.add(FieldError.tooShort("password", PASSWORD_MIN_LENGTH));
    }
    return List.copyOf(errors);
  }

  private int passwordLength() {
    String text = password.reveal();
    return text.codePointCount(0, text.length());
  }
}
