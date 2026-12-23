package bouquet.purchasing.calculation;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.OptionalInt;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u4")
@DisplayName("状態、余りと差、発注番号、送信ごとの番号、期限切れの案内（BR21.6、BR23.1、BR24.5、BR24.7、BR28.1）")
class PurchaseRulesTest {
  private static final LocalDate TODAY = LocalDate.of(2026, 4, 1);

  @Test
  @DisplayName("入荷待ちで入荷予定日が今日より前なら未入荷。今日の当日は入荷待ち")
  void decidesOverdueFromDate() {
    assertThat(PurchaseState.of("pending", TODAY, TODAY)).isEqualTo(PurchaseState.PENDING);
    assertThat(PurchaseState.of("pending", TODAY.minusDays(1), TODAY))
        .isEqualTo(PurchaseState.OVERDUE);
    assertThat(PurchaseState.of("pending", TODAY.plusDays(1), TODAY))
        .isEqualTo(PurchaseState.PENDING);
    assertThat(PurchaseState.of("received", TODAY.minusDays(9), TODAY))
        .isEqualTo(PurchaseState.RECEIVED);
    assertThat(PurchaseState.of("cancelled", TODAY.minusDays(9), TODAY))
        .isEqualTo(PurchaseState.CANCELLED);
  }

  @Test
  @DisplayName("状態は文字と記号で示し、取り消せるのは入荷待ちと未入荷だけ")
  void describesStates() {
    assertThat(PurchaseState.PENDING.label()).isEqualTo("入荷待ち");
    assertThat(PurchaseState.OVERDUE.label()).isEqualTo("未入荷");
    assertThat(PurchaseState.RECEIVED.label()).isEqualTo("入荷済み");
    assertThat(PurchaseState.CANCELLED.label()).isEqualTo("取り消し");
    assertThat(PurchaseState.OVERDUE.mark()).isNotBlank();
    assertThat(PurchaseState.PENDING.isOpen()).isTrue();
    assertThat(PurchaseState.OVERDUE.isOpen()).isTrue();
    assertThat(PurchaseState.RECEIVED.isOpen()).isFalse();
    assertThat(PurchaseState.CANCELLED.isOpen()).isFalse();
  }

  @Test
  @DisplayName("余りは発注する本数 − 必要な本数。0 なら余りなしと示す")
  void computesSurplus() {
    assertThat(Differences.surplus(200, 120)).isEqualTo(80);
    assertThat(Differences.surplusText(80)).isEqualTo("余り 80 本");
    assertThat(Differences.surplusText(0)).isEqualTo("余りなし");
  }

  @Test
  @DisplayName("入荷の差は、少なければ「本少ない」、多ければ「本多い」、同じなら示さない")
  void describesReceiptDifference() {
    assertThat(Differences.receiptText(90, 100)).isEqualTo("10 本少ない");
    assertThat(Differences.receiptText(110, 100)).isEqualTo("10 本多い");
    assertThat(Differences.receiptText(100, 100)).isEmpty();
  }

  @Test
  @DisplayName("発注番号は P と 6 桁。P999999 の次はない")
  void formatsNumbers() {
    assertThat(PurchaseNumbers.format(1)).isEqualTo("P000001");
    assertThat(PurchaseNumbers.format(999_999)).isEqualTo("P999999");
    assertThat(PurchaseNumbers.next(0)).isEqualTo(OptionalInt.of(1));
    assertThat(PurchaseNumbers.next(999_998)).isEqualTo(OptionalInt.of(999_999));
    assertThat(PurchaseNumbers.next(999_999)).isEmpty();
  }

  @Test
  @DisplayName("発注番号の形を確かめ、数の部分を読む")
  void parsesNumbers() {
    assertThat(PurchaseNumbers.isValid("P000001")).isTrue();
    assertThat(PurchaseNumbers.isValid("P999999")).isTrue();
    assertThat(PurchaseNumbers.isValid("P1")).isFalse();
    assertThat(PurchaseNumbers.isValid("P-1")).isFalse();
    assertThat(PurchaseNumbers.isValid("P0000001")).isFalse();
    assertThat(PurchaseNumbers.isValid("p000001")).isFalse();
    assertThat(PurchaseNumbers.isValid(null)).isFalse();
    assertThat(PurchaseNumbers.numberOf("P000042")).isEqualTo(OptionalInt.of(42));
    assertThat(PurchaseNumbers.numberOf("P-1")).isEmpty();
  }

  @Test
  @DisplayName("送信ごとの番号は 32 桁の 16 進数。空と空文字、長さと文字の違いは断る")
  void checksSubmissionKeys() {
    assertThat(SubmissionKeyForm.isValid("0123456789abcdef0123456789abcdef")).isTrue();
    assertThat(SubmissionKeyForm.isValid("0123456789ABCDEF0123456789ABCDEF")).isTrue();
    assertThat(SubmissionKeyForm.isValid("")).isFalse();
    assertThat(SubmissionKeyForm.isValid(null)).isFalse();
    assertThat(SubmissionKeyForm.isValid("0123456789abcdef0123456789abcde")).isFalse();
    assertThat(SubmissionKeyForm.isValid("0123456789abcdef0123456789abcdef0")).isFalse();
    assertThat(SubmissionKeyForm.isValid("0123456789abcdef0123456789abcdeg")).isFalse();
    assertThat(SubmissionKeyForm.generate()).matches("[0-9a-f]{32}");
    assertThat(SubmissionKeyForm.generate()).isNotEqualTo(SubmissionKeyForm.generate());
  }

  @Test
  @DisplayName("入荷した日 + 品質維持可能日数が今日より前のときだけ、期限切れの案内を出す。ちょうど今日は出さない")
  void warnsWhenExpiredOnArrival() {
    var received = LocalDate.of(2026, 4, 1);

    assertThat(Differences.isExpiredOnArrival(received, 3, LocalDate.of(2026, 4, 4))).isFalse();
    assertThat(Differences.isExpiredOnArrival(received, 3, LocalDate.of(2026, 4, 5))).isTrue();
    assertThat(Differences.isExpiredOnArrival(received, 3, LocalDate.of(2026, 4, 3))).isFalse();
  }

  @Test
  @DisplayName("仮の値は 1 か所にそろっている")
  void keepsAssumedValuesInOnePlace() {
    assertThat(PurchaseLimits.MAX_QUANTITY).isEqualTo(100_000);
    assertThat(PurchaseLimits.NUMBER_DIGITS).isEqualTo(6);
    assertThat(PurchaseLimits.MAX_NUMBER).isEqualTo(999_999);
    assertThat(PurchaseLimits.ARRIVAL_DAYS).isEqualTo(90);
    assertThat(List.of(PurchaseLimits.NUMBER_PREFIX)).containsExactly("P");
  }
}
