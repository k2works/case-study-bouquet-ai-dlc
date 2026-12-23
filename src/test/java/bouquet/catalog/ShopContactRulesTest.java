package bouquet.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.shared.FieldError;
import bouquet.shared.FieldErrors;
import bouquet.shared.InputNormalizer;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@Tag("u2")
@DisplayName("店の連絡先に入れられる値（BR10.1）")
class ShopContactRulesTest {
  private static final String PHONE_MESSAGE = "電話番号は、数字 10桁か 11桁で入れてください。";

  @ParameterizedTest
  @ValueSource(
      strings = {"03-1234-5678", "0312345678", "090-1234-5678", "０３－１２３４－５６７８", " 0120-000-000 "})
  @DisplayName("0 で始まる 10 桁か 11 桁の電話番号を、全角でも受け付ける")
  void acceptsPhoneNumber(String phoneNumber) {
    assertThat(errorsOf(phoneNumber, "10:00〜18:00")).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "",
        "031234567",
        "090123456789",
        "3-1234-56789",
        "03--1234-5678",
        "-0312345678",
        "03-1234-5678-",
        "03(1234)5678",
        "+81312345678"
      })
  @DisplayName("桁の数、始まりの 0、ハイフンの置き方が違う電話番号を断る")
  void rejectsPhoneNumber(String phoneNumber) {
    assertThat(errorsOf(phoneNumber, "10:00〜18:00"))
        .containsExactly(new FieldError("phoneNumber", PHONE_MESSAGE));
  }

  @Test
  @DisplayName("受付時間は 1 から 50 文字で、両方の誤りをまとめて返す")
  void checksReceptionHours() {
    assertThat(errorsOf("", ""))
        .containsExactly(
            new FieldError("phoneNumber", PHONE_MESSAGE),
            new FieldError("receptionHours", "受付時間を入れてください。"));
    assertThat(errorsOf("0312345678", "時".repeat(50))).isEmpty();
    assertThat(errorsOf("0312345678", "時".repeat(51)))
        .containsExactly(new FieldError("receptionHours", "50文字までで入れてください。"));
  }

  private static List<FieldError> errorsOf(String phoneNumber, String receptionHours) {
    var errors = new FieldErrors();
    CatalogRules.check(
        errors,
        new ShopContactInput(
            InputNormalizer.phoneNumber(phoneNumber), InputNormalizer.text(receptionHours)));
    return errors.isEmpty() ? List.of() : errors.toResult().refusal().fieldErrors();
  }
}
