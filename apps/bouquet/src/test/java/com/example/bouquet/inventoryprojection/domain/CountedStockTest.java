package com.example.bouquet.inventoryprojection.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u1")
@DisplayName("見込みの計算")
class CountedStockTest {

  private static final LocalDate TODAY = LocalDate.parse("2026-12-19");

  @Test
  @DisplayName("在庫 30 本で、12/21 に 5 本を出荷するなら、30、30、25、そのあとも 25 になる（計算の例のバラ）")
  void subtractsDemandFromItsDate() {
    assertThat(forecast(30, TODAY, Map.of(day(21), 5L)))
        .isEqualTo("30/0 30/0 25/0 25/0 25/0 25/0 25/0");
  }

  @Test
  @DisplayName("在庫 4 本で、出庫予定が 2、3、3 本なら、2、不足 1、不足 4 になり、不足は持ち越す（計算の例のカスミソウ）")
  void carriesShortageForward() {
    assertThat(forecast(4, TODAY, Map.of(day(19), 2L, day(20), 3L, day(21), 3L)))
        .isEqualTo("2/0 0/1 0/4 0/4 0/4 0/4 0/4");
  }

  @Test
  @DisplayName("ちょうど使い切る日は、0 本で、不足もない")
  void reachesZeroWithoutShortage() {
    assertThat(forecast(5, TODAY, Map.of(day(19), 5L, day(25), 1L)))
        .isEqualTo("0/0 0/0 0/0 0/0 0/0 0/0 0/1");
  }

  @Test
  @DisplayName("0 本と入力した在庫は、計算する。出庫予定があれば不足になる（BR6.4）")
  void calculatesFromZeroStock() {
    assertThat(forecast(0, TODAY, Map.of())).isEqualTo("0/0 0/0 0/0 0/0 0/0 0/0 0/0");
    assertThat(forecast(0, TODAY, Map.of(day(20), 5L))).isEqualTo("0/0 0/5 0/5 0/5 0/5 0/5 0/5");
  }

  @Test
  @DisplayName("入力した日から今日までの出庫予定も引く。入力した日の出庫は引き、その前の日の出庫は引かない（BR7.1）")
  void startsFromCountedDate() {
    assertThat(forecast(30, day(17), Map.of(day(16), 100L, day(17), 4L, day(18), 6L)))
        .isEqualTo("20/0 20/0 20/0 20/0 20/0 20/0 20/0");
  }

  @Test
  @DisplayName("今日より前に足りなくなっていれば、その不足も今日に持ち越す")
  void carriesShortageFromBeforeToday() {
    assertThat(forecast(5, day(17), Map.of(day(18), 8L, day(20), 1L)))
        .isEqualTo("0/3 0/4 0/4 0/4 0/4 0/4 0/4");
  }

  @Test
  @DisplayName("年末をまたいでも、日を飛ばさない")
  void crossesNewYear() {
    LocalDate yearEnd = LocalDate.parse("2026-12-29");
    LocalDate newYear = LocalDate.parse("2027-01-01");

    Map<LocalDate, Forecast> days =
        new CountedStock(10, yearEnd).forecast(yearEnd, 7, date -> date.equals(newYear) ? 3 : 0);

    assertThat(days.keySet())
        .containsExactlyElementsOf(yearEnd.datesUntil(yearEnd.plusDays(7)).toList());
    assertThat(days.get(newYear.minusDays(1))).isEqualTo(new Forecast(10, 0));
    assertThat(days.get(newYear)).isEqualTo(new Forecast(7, 0));
  }

  private static LocalDate day(int dayOfMonth) {
    return LocalDate.of(2026, 12, dayOfMonth);
  }

  /** 今日から 7 日間を、「見込み/不足」で並べる。 */
  private static String forecast(long quantity, LocalDate countedOn, Map<LocalDate, Long> demand) {
    return String.join(
        " ",
        new CountedStock(quantity, countedOn)
            .forecast(TODAY, 7, date -> demand.getOrDefault(date, 0L)).values().stream()
                .map(day -> day.available() + "/" + day.shortage())
                .toList());
  }
}
