package com.example.bouquet.inventoryprojection.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u6")
@DisplayName("花材の並べ替えと絞り込み")
class ForecastListTest {

  private static final LocalDate TODAY = LocalDate.parse("2026-12-20");
  private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-20T08:50:00+09:00");

  private final List<ForecastList.Line<String>> lines = new ArrayList<>();

  @Test
  @DisplayName("不足、廃棄、そのほかの順に並べ、同じまとまりの中は登録した順にする（BR16.1、AC4.4.5）")
  void arrangesByProblem() {
    add("問題なし 1", entered(10, TODAY), Map.of());
    add("廃棄 1", entered(10, TODAY.minusDays(3)), Map.of());
    add("不足 1", entered(1, TODAY), Map.of(TODAY.plusDays(6), 2L));
    add("問題なし 2", entered(10, TODAY), Map.of());
    add("廃棄 2", entered(10, TODAY.minusDays(6)), Map.of());
    add("不足 2", entered(0, TODAY), Map.of(TODAY, 1L));

    assertThat(names(false)).containsExactly("不足 1", "不足 2", "廃棄 1", "廃棄 2", "問題なし 1", "問題なし 2");
  }

  @Test
  @DisplayName("不足と廃棄の両方がある花材は、不足のまとまりに入れる（BR16.1）")
  void putsShortageBeforeDiscard() {
    add("廃棄だけ", entered(10, TODAY.minusDays(6)), Map.of());
    add("両方", entered(10, TODAY.minusDays(8)), Map.of(TODAY.plusDays(1), 1L));

    assertThat(names(false)).containsExactly("両方", "廃棄だけ");
  }

  @Test
  @DisplayName("期限切れだけの花材と、未入力の花材は、そのほかに入れ、絞り込むと外れる（BR16.1、BR16.2）")
  void treatsExpiredAndUnenteredAsOthers() {
    add("未入力", Optional.empty(), Map.of(TODAY, 5L));
    add("期限切れだけ", expired(), Map.of());
    add("廃棄", entered(10, TODAY.minusDays(6)), Map.of());
    add("不足", entered(0, TODAY), Map.of(TODAY, 1L));

    assertThat(names(false)).containsExactly("不足", "廃棄", "未入力", "期限切れだけ");
    assertThat(names(true)).containsExactly("不足", "廃棄");
  }

  @Test
  @DisplayName("不足も廃棄もなければ、絞り込むと 1 つも残らない（BR16.2）")
  void leavesNothingWithoutProblems() {
    add("問題なし", entered(10, TODAY), Map.of());

    assertThat(names(true)).isEmpty();
  }

  @Test
  @DisplayName("期間の外の不足と廃棄では、まとまりが変わらない。期間を延ばすと変わる（BR16.4）")
  void decidesWithinPeriod() {
    MaterialFacts late = new MaterialFacts(10, entered(10, TODAY), List.of(), Map.of());
    lines.add(new ForecastList.Line<>("7 日間", late.forecast(new Period(TODAY, 7))));
    lines.add(new ForecastList.Line<>("30 日間", late.forecast(new Period(TODAY, 30))));

    assertThat(names(true)).containsExactly("30 日間");
  }

  @Test
  @DisplayName("在庫が未入力で、期間の中に出庫予定がある花材だけを数える（BR16.3）")
  void countsUnenteredWithDemand() {
    add("未入力、出庫あり", Optional.empty(), Map.of(TODAY.plusDays(6), 1L));
    add("未入力、出庫は期間の外", Optional.empty(), Map.of(TODAY.plusDays(7), 1L));
    add("未入力、出庫なし", Optional.empty(), Map.of());
    add("0 本と入力、出庫あり", entered(0, TODAY), Map.of(TODAY, 1L));

    assertThat(new ForecastList<>(lines).unenteredWithDemand()).isEqualTo(1);
  }

  /** 品質維持日数は 7 日。今日入荷した分は、7 日間の表の中では廃棄にならない。 */
  private void add(String name, Optional<EnteredStock> stock, Map<LocalDate, Long> demand) {
    MaterialFacts facts = new MaterialFacts(7, stock, List.of(), demand);
    lines.add(new ForecastList.Line<>(name, facts.forecast(new Period(TODAY, 7))));
  }

  private static Optional<EnteredStock> entered(long quantity, LocalDate arrivedOn) {
    return Optional.of(new EnteredStock(NOW, List.of(new Lot(arrivedOn, quantity))));
  }

  /** 2 日前に入力し、昨日までに使えなくなった在庫。 */
  private static Optional<EnteredStock> expired() {
    return Optional.of(
        new EnteredStock(NOW.minusDays(2), List.of(new Lot(TODAY.minusDays(9), 10))));
  }

  private List<String> names(boolean onlyProblems) {
    return new ForecastList<>(lines)
        .arranged(onlyProblems).stream().map(ForecastList.Line::material).toList();
  }
}
