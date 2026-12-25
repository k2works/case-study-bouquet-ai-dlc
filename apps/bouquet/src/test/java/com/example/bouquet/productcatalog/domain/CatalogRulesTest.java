package com.example.bouquet.productcatalog.domain;

import static com.example.bouquet.shared.FieldError.Kind.DUPLICATE_MATERIAL;
import static com.example.bouquet.shared.FieldError.Kind.NOT_POSITIVE_INTEGER;
import static com.example.bouquet.shared.FieldError.Kind.REQUIRED;
import static com.example.bouquet.shared.FieldError.Kind.UNKNOWN_MATERIAL;
import static com.example.bouquet.shared.FieldError.inRow;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.productcatalog.domain.BouquetRegistration.Line;
import com.example.bouquet.shared.FieldError;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@Tag("u3")
@DisplayName("花材と花束の値の決まり")
class CatalogRulesTest {

  private static final Set<String> REGISTERED = Set.of("m-rose", "m-gypsophila");

  @Test
  @DisplayName("花材名は前後の空白（全角を含む）を除いて 50 文字まで。見た目の 1 文字を 1 と数える（BR18.1、AC1.1.3）")
  void limitsMaterialName() {
    String fifty = "花".repeat(49) + "👨‍👩‍👧";

    assertThat(new MaterialRegistration("　 " + fifty + " ", "5").validate()).isEmpty();
    assertThat(new MaterialRegistration(fifty + "花", "5").validate())
        .containsExactly(FieldError.tooLong("name", 50));
    assertThat(new MaterialRegistration(" 　", "5").validate())
        .containsExactly(FieldError.required("name"));
  }

  @Test
  @DisplayName("全角と半角、大文字と小文字は違う名前のまま残す（BR18.2）")
  void keepsWidthAndCase() {
    assertThat(new MaterialRegistration("ＲＯＳＥ", "5").name()).isEqualTo("ＲＯＳＥ");
    assertThat(new MaterialRegistration("rose", "5").name()).isEqualTo("rose");
  }

  @ParameterizedTest
  @ValueSource(strings = {"0", "-3", "1.5", "５", "五日", "2147483648", "99999999999999999999"})
  @DisplayName("品質維持日数が 1 以上の整数でなければ notPositiveInteger。故障にしない（BR18.3、SD19）")
  void refusesShelfLifeThatIsNotPositive(String shelfLifeDays) {
    assertThat(new MaterialRegistration("バラ（赤）", shelfLifeDays).validate())
        .containsExactly(FieldError.notPositiveInteger("shelfLifeDays"));
  }

  @Test
  @DisplayName("花材の誤りは、最初の 1 つで止めずにすべて返す（BR18.4）")
  void returnsEveryMaterialError() {
    assertThat(new MaterialRegistration("", "").validate())
        .containsExactly(FieldError.required("name"), FieldError.required("shelfLifeDays"));
    assertThat(new MaterialRegistration("花".repeat(51), "0").validate())
        .containsExactly(
            FieldError.tooLong("name", 50), FieldError.notPositiveInteger("shelfLifeDays"));
    assertThat(new MaterialRegistration("バラ（赤）", "2147483647").validate()).isEmpty();
  }

  @Test
  @DisplayName("花束名は 50 文字まで、価格は 1 以上の整数。ほかの花束と同じ名前でもよい（BR19.1、BR19.2）")
  void checksBouquetNameAndPrice() {
    assertThat(bouquet("花".repeat(50), "5500", line("m-rose", "5")).validate(REGISTERED)).isEmpty();
    assertThat(bouquet("花".repeat(51), "0", line("m-rose", "5")).validate(REGISTERED))
        .containsExactly(FieldError.tooLong("name", 50), FieldError.notPositiveInteger("price"));
    assertThat(bouquet(" ", "", line("m-rose", "5")).validate(REGISTERED))
        .containsExactly(FieldError.required("name"), FieldError.required("price"));
    assertThat(bouquet("春の花束", "５５００", line("m-rose", "5")).validate(REGISTERED))
        .containsExactly(FieldError.notPositiveInteger("price"));
  }

  @Test
  @DisplayName("構成がなければ emptyRecipe。行ごとに、空、本数、2 回目の花材、今ない花材を、すべて返す（BR19.3、AC1.2.2、AC1.2.3）")
  void checksRecipe() {
    assertThat(bouquet("春の花束", "5500").validate(REGISTERED))
        .containsExactly(FieldError.emptyRecipe("recipe"));
    assertThat(
            bouquet(
                    "春の花束",
                    "5500",
                    line("m-rose", "5"),
                    line("", ""),
                    line("m-rose", "0"),
                    line("m-gone", "1.5"))
                .validate(REGISTERED))
        .containsExactly(
            inRow(1, "materialId", REQUIRED),
            inRow(1, "quantity", REQUIRED),
            inRow(2, "materialId", DUPLICATE_MATERIAL),
            inRow(2, "quantity", NOT_POSITIVE_INTEGER),
            inRow(3, "materialId", UNKNOWN_MATERIAL),
            inRow(3, "quantity", NOT_POSITIVE_INTEGER));
  }

  @Test
  @DisplayName("写真があるときは、説明を 100 文字まで必須にする。写真がなければ説明は確かめない（BR20.3、AC1.2.4）")
  void checksPhotoDescription() {
    assertThat(PhotoDescription.validate("　赤いバラの花束 ", true)).isEmpty();
    assertThat(PhotoDescription.validate("説".repeat(100), true)).isEmpty();
    assertThat(PhotoDescription.validate("説".repeat(101), true))
        .containsExactly(FieldError.tooLong("photo.description", 100));
    assertThat(PhotoDescription.validate(" ", true))
        .containsExactly(FieldError.required("photo.description"));
    assertThat(PhotoDescription.validate("説".repeat(101), false)).isEmpty();
    assertThat(PhotoDescription.strip("　赤いバラの花束 ")).isEqualTo("赤いバラの花束");
  }

  @Test
  @DisplayName("直すときは notFound、invalidInput、conflict の順に確かめる（BR18.6、BR19.5）")
  void decidesInRuleOrder() {
    assertThat(UpdateCheck.decide(false, true, false, false)).isEqualTo(UpdateCheck.NOT_FOUND);
    assertThat(UpdateCheck.decide(true, true, false, false)).isEqualTo(UpdateCheck.INVALID_INPUT);
    assertThat(UpdateCheck.decide(true, false, false, false)).isEqualTo(UpdateCheck.CONFLICT);
    assertThat(UpdateCheck.decide(true, false, true, false)).isEqualTo(UpdateCheck.SAVE);
  }

  @Test
  @DisplayName("写真が中身なしの取り替えで、版の番号が違うときだけ、conflict を先に返す（RD27）")
  void putsConflictFirstForResentPhoto() {
    assertThat(UpdateCheck.decide(true, true, false, true)).isEqualTo(UpdateCheck.CONFLICT);
    assertThat(UpdateCheck.decide(true, true, true, true)).isEqualTo(UpdateCheck.INVALID_INPUT);
    assertThat(UpdateCheck.decide(false, true, false, true)).isEqualTo(UpdateCheck.NOT_FOUND);
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "-1", "1.0", "１", "abc", "2147483648"})
  @DisplayName("版の番号は文字で受け取り、0 以上の整数でなければ、どの版とも合わないとする（SD19）")
  void readsVersionText(String version) {
    assertThat(UpdateCheck.version(version)).isEmpty();
    assertThat(UpdateCheck.version(" 3 ")).hasValue(3);
  }

  private static BouquetRegistration bouquet(String name, String price, Line... recipe) {
    return new BouquetRegistration(name, price, List.of(recipe), true);
  }

  private static Line line(String materialId, String quantity) {
    return new Line(materialId, quantity);
  }
}
