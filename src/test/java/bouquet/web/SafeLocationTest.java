package bouquet.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u5")
@DisplayName("要求の場所に残す項目の許可の一覧（NFR3.27、NFR4.11）")
class SafeLocationTest {

  @Test
  @DisplayName("問い合わせがなければ、経路だけを返す")
  void keepsPathWithoutQuery() {
    assertThat(SafeLocation.of("/items", null)).isEqualTo("/items");
    assertThat(SafeLocation.of("/items", "")).isEqualTo("/items");
  }

  @Test
  @DisplayName("許可した名前と値の形は、元の順で残る")
  void keepsAllowedInOriginalOrder() {
    assertThat(SafeLocation.of("/forecast", "date=2026-04-06&days=7&columns=14"))
        .isEqualTo("/forecast?date=2026-04-06&days=7&columns=14");
    assertThat(SafeLocation.of("/purchases", "page=2&stopped=true&status=ordered"))
        .isEqualTo("/purchases?page=2&stopped=true&status=ordered");
  }

  @Test
  @DisplayName("U4 の入荷の比べの画面の item、gaps、ordered、required が残る")
  void keepsReceiptComparison() {
    var query = "item=A001&gaps=20260410:3,20260411:5&ordered=12&required=4";

    assertThat(SafeLocation.of("/purchases/P1/received", query))
        .isEqualTo("/purchases/P1/received?" + query);
  }

  @Test
  @DisplayName("一覧にない名前は捨てる")
  void dropsUnknownNames() {
    assertThat(SafeLocation.of("/x", "page=1&surprise=abc&other=1")).isEqualTo("/x?page=1");
  }

  @Test
  @DisplayName("値の形が外れたものは捨てる")
  void dropsMalformedValues() {
    assertThat(SafeLocation.of("/x", "page=abc&date=2026-4-6&status=UPPER&stopped=yes"))
        .isEqualTo("/x");
    assertThat(SafeLocation.of("/x", "page=1234567&page=12")).isEqualTo("/x?page=12");
  }

  @Test
  @DisplayName("検索の語、氏名、パスワードは、名前も値も残らない")
  void neverKeepsSearchWordsOrSecrets() {
    var query =
        "keyword=ZZ-MARK-1&customerName=ZZ-MARK-2&name=ZZ-MARK-3&phoneNumber=09011112222"
            + "&key=ZZ-MARK-4&password=ZZ-MARK-5&newPassword=ZZ-MARK-6&page=2";

    var location = SafeLocation.of("/orders", query);

    assertThat(location).isEqualTo("/orders?page=2").doesNotContain("ZZ-MARK");
  }

  @Test
  @DisplayName("戻り先 next は、経路の形のものだけが残る。外の場所は残らない")
  void keepsOnlyPathShapedNext() {
    assertThat(SafeLocation.of("/login", "next=%2Fbasic-info%2Fproducts%3Fpage%3D2"))
        .isEqualTo("/login?next=%2Fbasic-info%2Fproducts%3Fpage%3D2");
    assertThat(SafeLocation.of("/login", "next=https%3A%2F%2Fexample.com%2F")).isEqualTo("/login");
    assertThat(SafeLocation.of("/login", "next=%2F%2Fexample.com")).isEqualTo("/login");
  }

  @Test
  @DisplayName("読み取れない文字や、値のない名前は捨てる")
  void dropsUndecodableOrEmpty() {
    assertThat(SafeLocation.of("/x", "page=%ZZ&date&=1&&page=3")).isEqualTo("/x?page=3");
  }

  @Test
  @DisplayName("残す名前と残さない名前は、重ならない")
  void keptAndDroppedAreDisjoint() {
    assertThat(SafeLocation.keptNames()).doesNotContainAnyElementsOf(SafeLocation.droppedNames());
  }
}
