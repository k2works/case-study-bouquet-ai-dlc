package com.bouquet.web;

import com.bouquet.shared.FieldReason;
import com.bouquet.shared.Limits;
import java.util.stream.Stream;

/** ログインと会員登録の欄です。名前と上限から、誤りの理由の文章を作ります（BR8.1）。 */
public enum AccountField {
  NAME("name", "お名前", Limits.NAME_LENGTH),
  EMAIL("email", "メールアドレス", Limits.EMAIL_LENGTH),
  PHONE("phone", "電話番号", Limits.PHONE_LENGTH),
  PASSWORD("password", "パスワード", Limits.PASSWORD_MAX_LENGTH);

  /** ログインと会員登録の画面で使う、文章の表です。 */
  public static final FieldTexts TEXTS =
      new FieldTexts(
          Stream.of(values()).map(field -> field.field).toList(),
          error -> of(error.field()).messageOf(error.reason()));

  private final String field;
  private final String label;
  private final int limit;

  AccountField(String field, String label, int limit) {
    this.field = field;
    this.label = label;
    this.limit = limit;
  }

  private static AccountField of(String field) {
    return Stream.of(values())
        .filter(candidate -> candidate.field.equals(field))
        .findFirst()
        .orElseThrow(() -> new IllegalArgumentException("知らない欄です：" + field));
  }

  private String messageOf(FieldReason reason) {
    return switch (reason) {
      case EMPTY -> label + "を入力してください。";
      case TOO_LONG -> limit + " 文字以内で入力してください。";
      case TOO_SHORT -> label + "は " + Limits.PASSWORD_MIN_LENGTH + " 文字以上で入力してください。";
      case DUPLICATE -> "この" + label + "は、すでに登録されています。";
      case FORMAT, OUT_OF_RANGE, TOO_EARLY, TOO_LATE, NO_WINDOW ->
          this == EMAIL ? "メールアドレスの形で入力してください。例：name@example.com" : "使えない文字が入っています。入力し直してください。";
    };
  }
}
