package com.bouquet.staffconsole;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.projection.screen.ProjectionView.Day;
import com.bouquet.staffconsole.StockChart.Bar;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** 棒と目盛りと数値と日付の座標の一覧を、値と縦の幅から計算した期待値と比べます（BR39.3、BR39.4、BR39.1）。 */
@Tag("u9")
class StockChartTest {

  private static final LocalDate START = LocalDate.parse("2026-12-21");
  private static final String MINUS = "\u2212";

  /** 14 日分の在庫予定数だけを渡します。入荷、出庫、廃棄は、グラフが使わないことを示すため、でたらめな値にします。 */
  private static List<Day> days(int... balances) {
    List<Day> days = new ArrayList<>();
    for (int i = 0; i < balances.length; i++) {
      days.add(new Day(START.plusDays(i), 99 + i, 77, 55, balances[i], 33));
    }
    return days;
  }

  private static int[] repeated(int value, int count) {
    int[] values = new int[count];
    java.util.Arrays.fill(values, value);
    return values;
  }

  @Test
  void 範囲が_0_から_40_のとき_棒の位置と高さは_値と縦の幅から決まる() {
    int[] balances = repeated(0, 14);
    balances[0] = 35;
    balances[1] = 20;
    StockChart chart = StockChart.of(days(balances));

    // 上端 40、下端 0、間隔 10。上の余白 20、描く高さ 200。0 の線は下端（20 + 200）
    assertThat(chart.zeroY()).isEqualTo(220);
    assertThat(chart.bars()).hasSize(14);
    Bar first = chart.bars().get(0);
    assertThat(first.height()).isEqualTo(175);
    assertThat(first.y()).isEqualTo(220 - 175);
    assertThat(first.negative()).isFalse();
    assertThat(chart.bars().get(1).height()).isEqualTo(100);
    assertThat(chart.bars().get(1).y()).isEqualTo(120);
  }

  @Test
  void プラスの棒は_0_の線より上に_マイナスの棒は_0_の線より下に伸びる() {
    int[] balances = repeated(10, 14);
    balances[2] = -6;
    balances[3] = 40;
    StockChart chart = StockChart.of(days(balances));

    // 上端 40、下端 −10、間隔 10。範囲 50 に 200 を割る
    assertThat(chart.zeroY()).isEqualTo(20 + 40 * 200 / 50);
    Bar plus = chart.bars().get(3);
    assertThat(plus.y() + plus.height()).isEqualTo(chart.zeroY());
    assertThat(plus.height()).isEqualTo(160);
    Bar minus = chart.bars().get(2);
    assertThat(minus.negative()).isTrue();
    assertThat(minus.y()).isEqualTo(chart.zeroY());
    assertThat(minus.height()).isEqualTo(6 * 200 / 50);
    assertThat(minus.y() + minus.height()).isGreaterThan(chart.zeroY());
  }

  @Test
  void 値が_0_の棒は_高さが_0_で_数値は_0_の線の上にある() {
    int[] balances = repeated(5, 14);
    balances[4] = 0;
    balances[5] = -4;
    StockChart chart = StockChart.of(days(balances));

    Bar zero = chart.bars().get(4);
    assertThat(zero.height()).isZero();
    assertThat(zero.negative()).isFalse();
    assertThat(zero.valueText()).isEqualTo("0");
    assertThat(zero.valueY()).isLessThan(chart.zeroY());
  }

  @Test
  void マイナスの数値は_棒の下に_プラスと_0_の数値は_棒の上に置く() {
    int[] balances = repeated(8, 14);
    balances[1] = -6;
    StockChart chart = StockChart.of(days(balances));

    Bar minus = chart.bars().get(1);
    Bar plus = chart.bars().get(0);
    assertThat(minus.valueY()).isGreaterThan(minus.y() + minus.height());
    assertThat(plus.valueY()).isLessThan(plus.y());
  }

  @Test
  void 数値と日付は_枠の外に出ない() {
    int[] balances = repeated(0, 14);
    balances[0] = 99999;
    balances[1] = -99999;
    StockChart chart = StockChart.of(days(balances));

    assertThat(chart.bars())
        .allSatisfy(bar -> {
          assertThat(bar.valueY()).isBetween(0, chart.height());
          assertThat(bar.dateY()).isBetween(0, chart.height());
          assertThat(bar.y()).isBetween(0, chart.height());
          assertThat(bar.y() + bar.height()).isBetween(0, chart.height());
        });
  }

  @Test
  void 棒は_14_本が重ならず_左から日付の順に並び_枠の幅に収まる() {
    StockChart chart = StockChart.of(days(repeated(3, 14)));

    List<Bar> bars = chart.bars();
    for (int i = 1; i < bars.size(); i++) {
      assertThat(bars.get(i).x())
          .isGreaterThanOrEqualTo(bars.get(i - 1).x() + bars.get(i - 1).width());
    }
    assertThat(bars.get(0).x()).isGreaterThan(chart.plotLeft());
    Bar last = bars.get(13);
    assertThat(last.x() + last.width()).isLessThanOrEqualTo(chart.plotRight());
    assertThat(chart.plotRight()).isLessThanOrEqualTo(chart.width());
    assertThat(bars).extracting(Bar::dateText).startsWith("12/21", "12/22").endsWith("1/3");
  }

  @Test
  void 数値の中心は_棒の中心にそろう() {
    StockChart chart = StockChart.of(days(repeated(3, 14)));

    assertThat(chart.bars())
        .allSatisfy(bar -> assertThat(bar.centerX()).isEqualTo(bar.x() + bar.width() / 2));
  }

  @Test
  void 日が_14_日より少なくても_ある分だけ崩れずに描く() {
    StockChart three = StockChart.of(days(4, -2, 0));
    StockChart none = StockChart.of(List.of());

    assertThat(three.bars()).hasSize(3);
    assertThat(three.bars()).extracting(Bar::valueText).containsExactly("4", MINUS + "2", "0");
    assertThat(three.plotRight()).isLessThanOrEqualTo(three.width());
    assertThat(none.bars()).isEmpty();
    assertThat(none.ticks()).extracting(StockChart.Tick::label).containsExactly("0", "5");
  }

  @Test
  void 数値の文字は_マイナスにだけ_U_2212_の記号が付く() {
    StockChart chart = StockChart.of(days(12, -3, 0, -40, 7));

    assertThat(chart.bars())
        .extracting(Bar::valueText)
        .containsExactly("12", MINUS + "3", "0", MINUS + "40", "7");
    assertThat(chart.bars())
        .extracting(Bar::negative)
        .containsExactly(false, true, false, true, false);
  }

  @Test
  void 目盛りは_間隔ごとに左へ並び_0_の線には_0_と書く() {
    StockChart chart = StockChart.of(days(40, 3, -6));

    assertThat(chart.ticks())
        .extracting(StockChart.Tick::label)
        .containsExactly(MINUS + "10", "0", "10", "20", "30", "40");
    StockChart.Tick zero =
        chart.ticks().stream().filter(StockChart.Tick::zero).findFirst().orElseThrow();
    assertThat(zero.y()).isEqualTo(chart.zeroY());
    assertThat(zero.label()).isEqualTo("0");
    assertThat(chart.ticks()).filteredOn(StockChart.Tick::zero).hasSize(1);
    assertThat(chart.ticks().get(5).y()).isEqualTo(20);
  }

  @Test
  void すべて_0_のとき_棒の高さはすべて_0_で_0_の線は下端にある() {
    StockChart chart = StockChart.of(days(repeated(0, 14)));

    assertThat(chart.bars()).allSatisfy(bar -> assertThat(bar.height()).isZero());
    assertThat(chart.ticks()).extracting(StockChart.Tick::label).containsExactly("0", "5");
    assertThat(chart.zeroY()).isEqualTo(220);
  }

  @Test
  void すべてマイナスのとき_0_の線は上端にあり_棒は下へ伸びる() {
    StockChart chart = StockChart.of(days(repeated(-10, 14)));

    assertThat(chart.zeroY()).isEqualTo(20);
    assertThat(chart.bars())
        .allSatisfy(bar -> {
          assertThat(bar.negative()).isTrue();
          assertThat(bar.y()).isEqualTo(20);
          assertThat(bar.height()).isPositive();
        });
  }

  @Test
  void 文字は_日付と整数だけで_単品の名前などは入らない() {
    int[] balances = repeated(0, 14);
    balances[0] = 1234;
    balances[1] = -56;
    StockChart chart = StockChart.of(days(balances));

    String number = "(" + MINUS + ")?[0-9]+";
    String date = "[0-9]{1,2}/[0-9]{1,2}";
    assertThat(chart.ticks())
        .extracting(StockChart.Tick::label)
        .allMatch(text -> text.matches(number));
    assertThat(chart.bars()).extracting(Bar::valueText).allMatch(text -> text.matches(number));
    assertThat(chart.bars()).extracting(Bar::dateText).allMatch(text -> text.matches(date));
  }

  @Test
  void 代わりの文章は_同じ日と値から作った文章と同じである() {
    List<Day> days = days(35, 20, -6);

    assertThat(StockChart.of(days).summary()).isEqualTo(ChartSummary.of(days));
  }
}
