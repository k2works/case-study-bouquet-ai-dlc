package bouquet.ordering.calculation;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.YearMonth;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u7")
@DisplayName("出荷できずの月ごとの件数（BR42.3）")
class MonthlyCountsTest {
  @Test
  @DisplayName("0 件の月も補い、新しい月を先に並べる")
  void fillsEmptyMonths() {
    var counts = Map.of(YearMonth.of(2026, 2), 3, YearMonth.of(2026, 4), 1);

    var rows = MonthlyCounts.fill(YearMonth.of(2026, 1), YearMonth.of(2026, 4), counts);

    assertThat(rows)
        .containsExactly(
            new MonthCount(YearMonth.of(2026, 4), 1),
            new MonthCount(YearMonth.of(2026, 3), 0),
            new MonthCount(YearMonth.of(2026, 2), 3),
            new MonthCount(YearMonth.of(2026, 1), 0));
  }

  @Test
  @DisplayName("1 か月だけの範囲と、年をまたぐ範囲")
  void handlesSingleAndAcrossYears() {
    assertThat(MonthlyCounts.fill(YearMonth.of(2026, 4), YearMonth.of(2026, 4), Map.of()))
        .containsExactly(new MonthCount(YearMonth.of(2026, 4), 0));
    assertThat(MonthlyCounts.fill(YearMonth.of(2025, 12), YearMonth.of(2026, 1), Map.of()))
        .extracting(MonthCount::month)
        .containsExactly(YearMonth.of(2026, 1), YearMonth.of(2025, 12));
  }

  @Test
  @DisplayName("月の最初の日と、次の月の最初の日")
  void givesMonthBounds() {
    assertThat(MonthlyCounts.firstDay(YearMonth.of(2026, 2)).toString()).isEqualTo("2026-02-01");
    assertThat(MonthlyCounts.nextMonthFirstDay(YearMonth.of(2026, 12)).toString())
        .isEqualTo("2027-01-01");
  }
}
