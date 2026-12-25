package bouquet.ordering.calculation;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u6")
@DisplayName("届け日の変更の計算（BR36.1 から BR36.4、BR37.1）")
class DeliveryChangeRulesTest {
  private static final LocalDate TODAY = LocalDate.parse("2026-04-01");
  private static final LocalDate CURRENT = LocalDate.parse("2026-04-10");

  private static DeliveryChangeOutcome precheck(String status, LocalDate current, LocalDate to) {
    return DeliveryChangeRules.precheck(status, TODAY, current, to);
  }

  @Test
  @DisplayName("受付済みでない受注は、変更できない（NOT_ACCEPTED）。ほかの条件より先に答える")
  void refusesStatesOtherThanAccepted() {
    for (var status : List.of("bundled", "shipped", "could-not-ship", "cancelled")) {
      assertThat(precheck(status, CURRENT, LocalDate.parse("2026-04-20")))
          .as(status)
          .isEqualTo(DeliveryChangeOutcome.NOT_ACCEPTED);
    }
    assertThat(precheck("cancelled", CURRENT, CURRENT))
        .isEqualTo(DeliveryChangeOutcome.NOT_ACCEPTED);
  }

  @Test
  @DisplayName("今の届け日と同じ日は SAME_DATE。範囲の外でも同じ日なら SAME_DATE")
  void detectsSameDate() {
    assertThat(precheck("accepted", CURRENT, CURRENT)).isEqualTo(DeliveryChangeOutcome.SAME_DATE);
    var tomorrow = TODAY.plusDays(1);
    assertThat(precheck("accepted", tomorrow, tomorrow)).isEqualTo(DeliveryChangeOutcome.SAME_DATE);
  }

  @Test
  @DisplayName("範囲は今日 + 2 日から今日 + 90 日。両端を含み、前日と翌日は OUT_OF_RANGE")
  void checksRangeEdges() {
    assertThat(precheck("accepted", CURRENT, TODAY.plusDays(1)))
        .isEqualTo(DeliveryChangeOutcome.OUT_OF_RANGE);
    assertThat(precheck("accepted", CURRENT, TODAY.plusDays(2)))
        .isEqualTo(DeliveryChangeOutcome.CHANGEABLE);
    assertThat(precheck("accepted", CURRENT, TODAY.plusDays(90)))
        .isEqualTo(DeliveryChangeOutcome.CHANGEABLE);
    assertThat(precheck("accepted", CURRENT, TODAY.plusDays(91)))
        .isEqualTo(DeliveryChangeOutcome.OUT_OF_RANGE);
  }

  @Test
  @DisplayName("日本時間の日付が変わると、同じ新しい届け日が範囲の外になる")
  void rangeFollowsTheBusinessDate() {
    var date = LocalDate.parse("2026-04-03");
    assertThat(DeliveryChangeRules.precheck("accepted", TODAY, CURRENT, date))
        .isEqualTo(DeliveryChangeOutcome.CHANGEABLE);
    assertThat(DeliveryChangeRules.precheck("accepted", TODAY.plusDays(1), CURRENT, date))
        .isEqualTo(DeliveryChangeOutcome.OUT_OF_RANGE);
  }

  @Test
  @DisplayName("判定の結果から、変更できるかの種類を決める")
  void decidesOutcomeFromJudgement() {
    assertThat(DeliveryChangeRules.judged(true)).isEqualTo(DeliveryChangeOutcome.CHANGEABLE);
    assertThat(DeliveryChangeRules.judged(false)).isEqualTo(DeliveryChangeOutcome.NOT_CHANGEABLE);
  }

  @Test
  @DisplayName("種類から、確定の断りの理由を決める")
  void mapsOutcomeToRefusal() {
    assertThat(DeliveryChangeRules.refusalOf(DeliveryChangeOutcome.NOT_ACCEPTED))
        .isEqualTo("transition-not-allowed");
    assertThat(DeliveryChangeRules.refusalOf(DeliveryChangeOutcome.OUT_OF_RANGE))
        .isEqualTo("out-of-range");
    assertThat(DeliveryChangeRules.refusalOf(DeliveryChangeOutcome.SAME_DATE))
        .isEqualTo("invalid-input");
    assertThat(DeliveryChangeRules.refusalOf(DeliveryChangeOutcome.NOT_CHANGEABLE))
        .isEqualTo("materials-not-available");
    assertThat(DeliveryChangeRules.refusalOf(DeliveryChangeOutcome.CHANGEABLE)).isNull();
  }

  @Test
  @DisplayName("近い日は、今の届け日を除き、近い順に最大 3 つ。同じ近さは早い日")
  void picksNearDates() {
    var chosen = LocalDate.parse("2026-04-12");
    var acceptable =
        List.of(
            LocalDate.parse("2026-04-10"),
            LocalDate.parse("2026-04-11"),
            LocalDate.parse("2026-04-13"),
            LocalDate.parse("2026-04-14"),
            LocalDate.parse("2026-04-09"),
            LocalDate.parse("2026-04-12"));

    var near = DeliveryChangeRules.nearDates(chosen, CURRENT, acceptable);

    assertThat(near)
        .containsExactly(
            LocalDate.parse("2026-04-11"),
            LocalDate.parse("2026-04-13"),
            LocalDate.parse("2026-04-14"));
  }

  @Test
  @DisplayName("受けられる日がなければ空。元の一覧を変えない")
  void returnsNothingWhenNoDates() {
    var only = List.of(CURRENT);
    assertThat(DeliveryChangeRules.nearDates(LocalDate.parse("2026-04-12"), CURRENT, only))
        .isEmpty();
    assertThat(only).containsExactly(CURRENT);
  }

  @Test
  @DisplayName("範囲の文言は、今日から数えた最初と最後の日を示す")
  void messagesTheRange() {
    assertThat(DeliveryDates.rangeMessage(TODAY)).isEqualTo("お届け日は 4月3日 から 6月30日 の間で選んでください。");
  }

  @Test
  @DisplayName("履歴に残す日付の食い違いと切れ目を見つける")
  void findsBrokenChains() {
    var a = LocalDate.parse("2026-04-10");
    var b = LocalDate.parse("2026-04-12");
    var c = LocalDate.parse("2026-04-15");
    assertThat(
            DeliveryChangeRules.isChainIntact(
                List.of(
                    new DeliveryChangeRules.Link(1, a, b), new DeliveryChangeRules.Link(2, b, c))))
        .isTrue();
    assertThat(
            DeliveryChangeRules.isChainIntact(
                List.of(
                    new DeliveryChangeRules.Link(1, a, b), new DeliveryChangeRules.Link(3, b, c))))
        .isFalse();
    assertThat(
            DeliveryChangeRules.isChainIntact(
                List.of(
                    new DeliveryChangeRules.Link(1, a, b), new DeliveryChangeRules.Link(2, a, c))))
        .isFalse();
    assertThat(DeliveryChangeRules.isChainIntact(List.of(new DeliveryChangeRules.Link(2, a, b))))
        .isFalse();
  }
}
