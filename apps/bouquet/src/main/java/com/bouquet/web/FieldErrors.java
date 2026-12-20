package com.bouquet.web;

import com.bouquet.shared.FieldError;
import com.bouquet.shared.FieldReason;
import com.bouquet.shared.Result;
import java.util.List;
import org.springframework.web.servlet.ModelAndView;

/** 入力の画面に出す、欄ごとの誤りの理由です（BR8.1、BR8.2）。並びは、画面の欄の順です。 */
public final class FieldErrors {

  private final List<FieldError> errors;
  private final FieldTexts texts;

  private FieldErrors(List<FieldError> errors, FieldTexts texts) {
    this.errors = errors;
    this.texts = texts;
  }

  static FieldErrors of(Result<?> result, FieldTexts texts) {
    return new FieldErrors(
        result instanceof Result.Refused<?> refused ? refused.errors() : List.of(), texts);
  }

  /** 断りか故障を、画面の上の知らせにします。欄の誤りがあれば、欄ごとの理由も加えます。 */
  public static ModelAndView show(Result<?> result, FieldTexts texts, ModelAndView page) {
    FieldErrors errors = of(result, texts);
    return errors.count() == 0
        ? Alert.of(result).addTo(page)
        : Alert.ofInput(errors.count() + " か所を直してください。")
            .addTo(page)
            .addObject("fieldErrors", errors);
  }

  /** 欄の理由の文章です。誤りがなければ null です。 */
  public String get(String field) {
    return errors.stream()
        .filter(error -> error.field().equals(field))
        .findFirst()
        .map(texts::messageOf)
        .orElse(null);
  }

  /** 画面を開いたときに、キーボードの位置を移す欄かどうかです。 */
  public boolean isFirst(String field) {
    return errors.getFirst().field().equals(field);
  }

  /** 登録済みのメールアドレスで、ログインへ案内するかどうかです。 */
  public boolean isDuplicate() {
    return errors.stream().anyMatch(error -> error.reason() == FieldReason.DUPLICATE);
  }

  int count() {
    return errors.size();
  }
}
