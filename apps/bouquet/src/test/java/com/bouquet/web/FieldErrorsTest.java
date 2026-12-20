package com.bouquet.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.shared.FieldError;
import com.bouquet.shared.FieldReason;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.servlet.ModelAndView;

/** 欄ごとの理由の文章を確かめます（BR8.1、interaction-spec.md の「入力の誤りの文章」）。 */
@Tag("u2")
class FieldErrorsTest {

  @ParameterizedTest
  @CsvSource({
    "name, EMPTY, お名前を入力してください。",
    "phone, EMPTY, 電話番号を入力してください。",
    "name, TOO_LONG, 100 文字以内で入力してください。",
    "email, TOO_LONG, 254 文字以内で入力してください。",
    "phone, TOO_LONG, 20 文字以内で入力してください。",
    "password, TOO_LONG, 128 文字以内で入力してください。",
    "password, TOO_SHORT, パスワードは 12 文字以上で入力してください。",
    "name, FORMAT, 使えない文字が入っています。入力し直してください。",
    "email, FORMAT, メールアドレスの形で入力してください。例：name@example.com",
    "email, DUPLICATE, このメールアドレスは、すでに登録されています。"
  })
  void 欄と理由から_文章を作る(String field, FieldReason reason, String text) {
    FieldErrors errors =
        FieldErrors.of(
            Result.invalid(List.of(new FieldError(field, null, reason, "300"))),
            AccountField.TEXTS);

    assertThat(errors.get(field)).isEqualTo(text);
    assertThat(errors.isDuplicate()).isEqualTo(reason == FieldReason.DUPLICATE);
  }

  @Test
  void 最初の欄と_直す欄の数が分かる() {
    FieldErrors errors =
        FieldErrors.of(
            Result.invalid(
                List.of(
                    new FieldError("email", FieldReason.EMPTY),
                    new FieldError("password", FieldReason.EMPTY))),
            AccountField.TEXTS);

    assertThat(errors.isFirst("email")).isTrue();
    assertThat(errors.isFirst("password")).isFalse();
    assertThat(errors.count()).isEqualTo(2);
    assertThat(errors.get("name")).isNull();
  }

  @Test
  void 欄の誤りなら_画面の上に数を_欄ごとに理由を出す() {
    ModelAndView page =
        FieldErrors.show(
            Result.invalid(List.of(new FieldError("name", FieldReason.EMPTY))),
            AccountField.TEXTS,
            new ModelAndView("form"));

    assertThat(page.getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
    assertThat(page.getModel().get("alert"))
        .isInstanceOfSatisfying(
            Alert.class, alert -> assertThat(alert.text()).isEqualTo("1 か所を直してください。"));
    assertThat(page.getModel().get("fieldErrors"))
        .isInstanceOfSatisfying(
            FieldErrors.class, errors -> assertThat(errors.get("name")).isNotNull());
  }

  @Test
  void 欄の誤りでなければ_画面の上の知らせだけを出す() {
    for (Result<?> result :
        List.of(Result.refused(RefusalReason.CREDENTIALS_MISMATCH), Result.failed())) {
      ModelAndView page = FieldErrors.show(result, AccountField.TEXTS, new ModelAndView("form"));

      assertThat(page.getModel().get("alert")).isEqualTo(Alert.of(result));
      assertThat(page.getModel()).doesNotContainKey("fieldErrors");
    }
  }
}
