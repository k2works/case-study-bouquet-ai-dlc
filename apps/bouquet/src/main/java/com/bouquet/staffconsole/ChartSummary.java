package com.bouquet.staffconsole;

import com.bouquet.projection.screen.ProjectionView.Day;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 在庫推移のグラフの代わりの文章です（BR39.5）。画像の説明（aria-label）に入れます。
 *
 * <p>文字は、固定の言葉と日付と整数だけです。単品の名前は入れません（NFR5.49）。
 */
final class ChartSummary {

  /** 日付を並べる不足の日の数の上限。残りは「ほか N 日」にします。 */
  private static final int MAX_LISTED = 3;

  private ChartSummary() {}

  /** 日付と在庫予定数から、最も多い日と不足する日を伝える文章を作ります。 */
  static String of(List<Day> days) {
    if (days.isEmpty()) {
      return "在庫予定数の推移です。表示できる日がありません。";
    }
    return "在庫予定数の推移です。" + highestOf(days) + shortagesOf(days);
  }

  /** 最も多い日です。同じ値が複数あれば、日付の早い日です。 */
  private static String highestOf(List<Day> days) {
    Day highest = days.stream().max(Comparator.comparingInt(Day::balance)).orElseThrow();
    Day first =
        days.stream().filter(day -> day.balance() == highest.balance()).findFirst().orElseThrow();
    return "最も多い日は "
        + ChartText.date(first.date())
        + " の "
        + ChartText.signed(first.balance())
        + " 本です。";
  }

  private static String shortagesOf(List<Day> days) {
    List<Day> lacking = days.stream().filter(day -> day.balance() < 0).toList();
    if (lacking.isEmpty()) {
      return "不足する日はありません。";
    }
    String listed =
        lacking.stream()
            .limit(MAX_LISTED)
            .map(day -> ChartText.date(day.date()) + " に " + -(long) day.balance() + " 本不足")
            .collect(Collectors.joining("、"));
    int rest = lacking.size() - MAX_LISTED;
    return "不足する日は " + listed + (rest > 0 ? "、ほか " + rest + " 日" : "") + "です。";
  }
}
