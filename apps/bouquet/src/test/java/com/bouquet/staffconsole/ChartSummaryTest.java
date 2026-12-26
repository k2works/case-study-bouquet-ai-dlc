package com.bouquet.staffconsole;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.projection.screen.ProjectionView.Day;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** グラフの代わりの文章（画像の説明）を、最も多い日と不足する日で確かめます（BR39.5）。 */
@Tag("u9")
class ChartSummaryTest {

  private static final LocalDate START = LocalDate.parse("2026-12-21");
  private static final String MINUS = "\u2212";

  private static List<Day> days(int... balances) {
    List<Day> days = new ArrayList<>();
    for (int i = 0; i < balances.length; i++) {
      days.add(new Day(START.plusDays(i), 11, 22, 33, balances[i], 44));
    }
    return days;
  }

  @Test
  void 最も多い日の日付と数量を伝え_不足する日がなければ_ないと言う() {
    assertThat(ChartSummary.of(days(20, 35, 30)))
        .isEqualTo("在庫予定数の推移です。最も多い日は 12/22 の 35 本です。不足する日はありません。");
  }

  @Test
  void 不足する日は_日付と不足の数量を_絶対値で伝える() {
    assertThat(ChartSummary.of(days(20, 10, -6, 3)))
        .isEqualTo("在庫予定数の推移です。最も多い日は 12/21 の 20 本です。不足する日は 12/23 に 6 本不足です。");
  }

  @Test
  void 不足する日が_3_日なら_すべて日付の順に並べる() {
    assertThat(ChartSummary.of(days(5, -1, -2, 4, -3)))
        .isEqualTo(
            "在庫予定数の推移です。最も多い日は 12/21 の 5 本です。不足する日は 12/22 に 1 本不足、12/23 に 2 本不足、12/25 に 3 本不足です。");
  }

  @Test
  void 不足する日が_4_日以上なら_3_日までと_ほか_N_日にする() {
    assertThat(ChartSummary.of(days(5, -1, -2, -3, -4)))
        .endsWith("不足する日は 12/22 に 1 本不足、12/23 に 2 本不足、12/24 に 3 本不足、ほか 1 日です。");
    assertThat(ChartSummary.of(days(9, -1, -2, -3, -4, -5, -6)))
        .endsWith("不足する日は 12/22 に 1 本不足、12/23 に 2 本不足、12/24 に 3 本不足、ほか 3 日です。");
  }

  @Test
  void 最も多い日がマイナスでも_その日と数量を言う() {
    assertThat(ChartSummary.of(days(-8, -3, -20)))
        .isEqualTo(
            "在庫予定数の推移です。最も多い日は 12/22 の "
                + MINUS
                + "3 本です。不足する日は 12/21 に 8 本不足、12/22 に 3 本不足、12/23 に 20 本不足です。");
  }

  @Test
  void すべて_0_のときは_最初の日を最も多い日として_不足はない() {
    assertThat(ChartSummary.of(days(0, 0, 0)))
        .isEqualTo("在庫予定数の推移です。最も多い日は 12/21 の 0 本です。不足する日はありません。");
  }

  @Test
  void 最も多い日が複数あるときは_日付の早い日を伝える() {
    assertThat(ChartSummary.of(days(3, 9, 9, 1))).contains("最も多い日は 12/22 の 9 本です");
  }

  @Test
  void 日がないときは_表示できる日がないと言う() {
    assertThat(ChartSummary.of(List.of())).isEqualTo("在庫予定数の推移です。表示できる日がありません。");
  }

  @Test
  void 文章は_固定の言葉と日付と整数だけで_できている() {
    String text = ChartSummary.of(days(5, -1, -2, -3, -4, 40));

    String stripped =
        text.replaceAll("[0-9]+", "").replace("/", "").replace(" ", "").replace(MINUS, "");
    assertThat(stripped).matches("[在庫予定数の推移です。最も多い日は本不足する日にほか、]+");
  }
}
