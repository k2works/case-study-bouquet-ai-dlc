package bouquet.ordering.calculation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u5")
@DisplayName("受注の計算（BR30.1、BR31.1、BR31.3、BR31.4、BR32.1、BR34.1、BR35.2）")
class OrderingCalculationTest {
  private static final LocalDate TODAY = LocalDate.parse("2026-04-01");

  // ---- 届け日 ----

  @Test
  @DisplayName("届け日は今日 + 2 日から今日 + 90 日。両端を含み、1 日外は含まない。出荷日は前日")
  void deliveryRange() {
    assertThat(DeliveryDates.earliest(TODAY)).isEqualTo(LocalDate.parse("2026-04-03"));
    assertThat(DeliveryDates.latest(TODAY)).isEqualTo(LocalDate.parse("2026-06-30"));
    assertThat(DeliveryDates.isInRange(TODAY, LocalDate.parse("2026-04-02"))).isFalse();
    assertThat(DeliveryDates.isInRange(TODAY, LocalDate.parse("2026-04-03"))).isTrue();
    assertThat(DeliveryDates.isInRange(TODAY, LocalDate.parse("2026-06-30"))).isTrue();
    assertThat(DeliveryDates.isInRange(TODAY, LocalDate.parse("2026-07-01"))).isFalse();
    assertThat(DeliveryDates.shipDateOf(LocalDate.parse("2026-04-03")))
        .isEqualTo(LocalDate.parse("2026-04-02"));
    assertThat(DeliveryDates.deliveryDateOf(LocalDate.parse("2026-04-02")))
        .isEqualTo(LocalDate.parse("2026-04-03"));
  }

  @Test
  @DisplayName("日本時間の 23 時 59 分と 0 時 0 分で、最初の届け日が変わる")
  void firstDeliveryDateChangesAtMidnightInJapan() {
    var zone = ZoneId.of("Asia/Tokyo");
    var before = Instant.parse("2026-04-01T14:59:00Z").atZone(zone).toLocalDate();
    var after = Instant.parse("2026-04-01T15:00:00Z").atZone(zone).toLocalDate();

    assertThat(DeliveryDates.earliest(before)).isEqualTo(LocalDate.parse("2026-04-03"));
    assertThat(DeliveryDates.earliest(after)).isEqualTo(LocalDate.parse("2026-04-04"));
  }

  @Test
  @DisplayName("近い日は、選んだ日に近い順で、同じ近さは早い日。3 つまで。選んだ日は含めない")
  void nearestDates() {
    var chosen = LocalDate.parse("2026-04-10");
    var acceptable =
        List.of("2026-04-08", "2026-04-12", "2026-04-11", "2026-04-09", "2026-04-10", "2026-04-20")
            .stream()
            .map(LocalDate::parse)
            .toList();

    assertThat(NearestDates.nearest(chosen, acceptable, 3))
        .containsExactly(
            LocalDate.parse("2026-04-09"),
            LocalDate.parse("2026-04-11"),
            LocalDate.parse("2026-04-08"));
    assertThat(NearestDates.nearest(chosen, List.of(), 3)).isEmpty();
  }

  // ---- 注文番号 ----

  @Test
  @DisplayName("注文番号は O と 6 桁。1 と 999999 だけが作れ、0 と 1000000 は作れない")
  void orderNumberForm() {
    assertThat(OrderNumberForm.format(1)).isEqualTo("O000001");
    assertThat(OrderNumberForm.format(999_999)).isEqualTo("O999999");
    assertThatThrownBy(() -> OrderNumberForm.format(0))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> OrderNumberForm.format(1_000_000))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(OrderNumberForm.isValid("O000123")).isTrue();
    for (var bad : List.of("o000123", "O12345", "O1234567", "P000123", "O00012a", "")) {
      assertThat(OrderNumberForm.isValid(bad)).as(bad).isFalse();
    }
    assertThat(OrderNumberForm.isNearLimit(899_999)).isFalse();
    assertThat(OrderNumberForm.isNearLimit(900_000)).isTrue();
  }

  // ---- 下書き ----

  @Test
  @DisplayName("下書きは、24 時間の 1 秒前までは残り、ちょうどで切れる")
  void draftExpiry() {
    var written = Instant.parse("2026-04-01T00:00:00Z");

    assertThat(DraftLimits.isExpired(written, written.plusSeconds(24 * 3600 - 1))).isFalse();
    assertThat(DraftLimits.isExpired(written, written.plusSeconds(24 * 3600))).isTrue();
  }

  // ---- 入力 ----

  @Test
  @DisplayName("境目の長さの入力は通り、1 文字多いと直す点が項目ごとに出る")
  void inputBoundaries() {
    var ok =
        OrderInputRules.check(
            "あ".repeat(50), "い".repeat(100), "090-1234-5678", "う".repeat(50), "え".repeat(100));
    assertThat(ok.isValid()).isTrue();
    assertThat(ok.checked().recipientPhone()).isEqualTo("09012345678");

    var ng =
        OrderInputRules.check(
            "あ".repeat(51), "い".repeat(101), "123456789", "う".repeat(51), "え".repeat(101));
    assertThat(ng.problems())
        .extracting(OrderInputRules.Problem::field)
        .containsExactly(
            "recipientName", "recipientAddress", "senderName", "recipientPhone", "message");
  }

  @Test
  @DisplayName("電話番号は数字 10 桁か 11 桁。9 桁と 12 桁と数字以外は直す")
  void phoneBoundaries() {
    for (var phone : List.of("0312345678", "03-1234-5678", "09012345678")) {
      assertThat(OrderInputRules.check("a", "b", phone, "c", "").isValid()).as(phone).isTrue();
    }
    for (var phone : List.of("031234567", "031234567890", "03-12AB-5678", "", "０９０１２３４５６７８")) {
      assertThat(OrderInputRules.check("a", "b", phone, "c", "").isValid()).as(phone).isFalse();
    }
  }

  @Test
  @DisplayName("必須の項目が空なら直す。前後の空白は除いてから数える。メッセージは空でよい")
  void requiredAndStrip() {
    var empty = OrderInputRules.check("  ", "", "0312345678", " ", "");
    assertThat(empty.problems())
        .extracting(OrderInputRules.Problem::field)
        .containsExactly("recipientName", "recipientAddress", "senderName");

    var spaced = OrderInputRules.check(" " + "あ".repeat(50) + " ", "b", "0312345678", "c", "  ");
    assertThat(spaced.isValid()).isTrue();
    assertThat(spaced.checked().message()).isEmpty();
    assertThat(OrderInputRules.check("a\u0000", "b", "0312345678", "c", "").isValid()).isFalse();
  }

  // ---- 状態 ----

  @Test
  @DisplayName("状態の移り変わりは表のとおり。日付の条件も守る")
  void stateTransitions() {
    var ship = TODAY;
    assertThat(OrderStates.canMove("accepted", "bundled", TODAY, ship)).isTrue();
    assertThat(OrderStates.canMove("accepted", "bundled", TODAY.minusDays(1), ship)).isFalse();
    assertThat(OrderStates.canMove("accepted", "bundled", TODAY.plusDays(1), ship)).isFalse();
    assertThat(OrderStates.canMove("accepted", "could-not-ship", TODAY, ship)).isTrue();
    assertThat(OrderStates.canMove("accepted", "could-not-ship", TODAY.plusDays(5), ship)).isTrue();
    assertThat(OrderStates.canMove("accepted", "could-not-ship", TODAY.minusDays(1), ship))
        .isFalse();
    assertThat(OrderStates.canMove("accepted", "cancelled", TODAY.minusDays(30), ship)).isTrue();
    assertThat(OrderStates.canMove("bundled", "shipped", TODAY.minusDays(30), ship)).isTrue();
    assertThat(OrderStates.canMove("shipped", "cancelled", TODAY, ship)).isFalse();
    assertThat(OrderStates.canMove("cancelled", "accepted", TODAY, ship)).isFalse();
    assertThat(OrderStates.canMove("bundled", "cancelled", TODAY, ship)).isFalse();
  }

  @Test
  @DisplayName("5 つの状態の名前を示せる。知らない状態は例外")
  void stateLabels() {
    assertThat(OrderStates.ALL.stream().map(OrderStates::labelOf))
        .containsExactly("受付済み", "結束済み", "出荷済み", "出荷できず", "取り消し");
    assertThat(OrderStates.isKnown("shipped")).isTrue();
    assertThat(OrderStates.isKnown("lost")).isFalse();
    assertThatThrownBy(() -> OrderStates.labelOf("lost"))
        .isInstanceOf(IllegalArgumentException.class);
  }

  // ---- 検索の語 ----

  @Test
  @DisplayName("検索の語は、空白を整え、長すぎれば切る。LIKE の記号は逃がす")
  void searchWords() {
    assertThat(SearchWords.clean("  山田   花子 ")).isEqualTo("山田 花子");
    assertThat(SearchWords.clean("あ".repeat(60))).hasSize(50);
    assertThat(SearchWords.escapeLike("a%b_c\\")).isEqualTo("a\\%b\\_c\\\\");
    assertThat(SearchWords.asOrderNumber(" ｏ０００００１ ")).contains("O000001");
    assertThat(SearchWords.asOrderNumber("山田")).isEmpty();
  }
}
