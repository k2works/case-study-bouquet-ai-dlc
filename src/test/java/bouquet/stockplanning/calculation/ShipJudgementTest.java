package bouquet.stockplanning.calculation;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.stockplanning.calculation.ShipJudgement.Blocker;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u5")
@DisplayName("出荷日を受けられるかの判定（K7、BR30.2、BR31.7）")
class ShipJudgementTest {
  private static final LocalDate TODAY = LocalDate.parse("2026-04-01");
  private static final int LEAD = 2;

  /** 不足の日から発注リードタイム（2 日）を引いた日が、発注の最終日。 */
  private static Shortage shortage(String item, String date, int quantity) {
    var day = LocalDate.parse(date);
    var deadline = day.minusDays(LEAD);
    return new Shortage(item, day, quantity, deadline, !TODAY.isAfter(deadline), List.of());
  }

  @Test
  @DisplayName("不足が増えなければ受ける。何も保存しない（引数を変えない）")
  void acceptsWhenNothingNew() {
    var before = List.of(shortage("A", "2026-04-02", 3));
    var after = List.of(shortage("A", "2026-04-02", 3));

    assertThat(ShipJudgement.judge(TODAY, before, after).acceptable()).isTrue();
    assertThat(before).hasSize(1);
  }

  @Test
  @DisplayName("生じた不足の日が、今日 + リードタイムちょうどなら受ける")
  void acceptsAtLeadTime() {
    var after = List.of(shortage("A", "2026-04-03", 5));

    var judgement = ShipJudgement.judge(TODAY, List.of(), after);

    assertThat(judgement.acceptable()).isTrue();
    assertThat(judgement.blockers()).isEmpty();
  }

  @Test
  @DisplayName("生じた不足の日が、今日 + リードタイムの 1 日前なら受けず、原因の不足だけを返す")
  void refusesOneDayBefore() {
    var after = List.of(shortage("A", "2026-04-02", 5), shortage("B", "2026-04-20", 1));

    var judgement = ShipJudgement.judge(TODAY, List.of(), after);

    assertThat(judgement.acceptable()).isFalse();
    assertThat(judgement.blockers())
        .containsExactly(
            new Blocker("A", LocalDate.parse("2026-04-02"), 5, LocalDate.parse("2026-04-03")));
  }

  @Test
  @DisplayName("前からあった間に合わない不足は、原因にしない。増えた分があれば原因にする")
  void existingLateShortageIsNotCause() {
    var before = List.of(shortage("A", "2026-04-02", 3));

    assertThat(
            ShipJudgement.judge(TODAY, before, List.of(shortage("A", "2026-04-02", 3)))
                .acceptable())
        .isTrue();
    var grown = ShipJudgement.judge(TODAY, before, List.of(shortage("A", "2026-04-02", 4)));
    assertThat(grown.acceptable()).isFalse();
    assertThat(grown.blockers()).extracting(Blocker::quantity).containsExactly(4);
  }

  @Test
  @DisplayName("原因は単品と日の順に並ぶ")
  void sortsBlockers() {
    var after =
        List.of(
            shortage("B", "2026-04-02", 1),
            shortage("A", "2026-04-02", 1),
            shortage("A", "2026-04-01", 1));

    assertThat(ShipJudgement.judge(TODAY, List.of(), after).blockers())
        .extracting(Blocker::itemCode, Blocker::date)
        .containsExactly(
            org.assertj.core.groups.Tuple.tuple("A", LocalDate.parse("2026-04-01")),
            org.assertj.core.groups.Tuple.tuple("A", LocalDate.parse("2026-04-02")),
            org.assertj.core.groups.Tuple.tuple("B", LocalDate.parse("2026-04-02")));
  }
}
