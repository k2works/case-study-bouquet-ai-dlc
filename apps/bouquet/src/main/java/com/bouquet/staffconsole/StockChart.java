package com.bouquet.staffconsole;

import com.bouquet.projection.screen.ProjectionView.Day;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * 在庫推移の棒グラフの、棒と目盛りと数値と日付の座標の一覧です（BR39.1、BR39.3、BR39.4）。
 *
 * <p>日付と在庫予定数（balance）だけから決まります。値を計算し直さず、画面の外のものを呼びません。座標は、テンプレートがそのまま SVG に書き出します。
 *
 * @param width 全体の幅
 * @param height 全体の高さ
 * @param plotLeft 目盛りの線の左端
 * @param plotRight 目盛りの線の右端
 * @param labelX 目盛りの数値の右端の位置
 * @param zeroY 0 の線の位置
 * @param ticks 目盛りの線と数値。下から上の順
 * @param bars 日ごとの棒。日付の順
 */
public record StockChart(
    int width,
    int height,
    int plotLeft,
    int plotRight,
    int labelX,
    int zeroY,
    List<Tick> ticks,
    List<Bar> bars) {

  /** 目盛りの数値の左の幅。 */
  private static final int AXIS_WIDTH = 48;

  /** 1 日あたりの幅と、棒の幅。 */
  private static final int PITCH = 48;

  private static final int BAR_WIDTH = 28;

  /** 右の余白。 */
  private static final int RIGHT_PADDING = 8;

  /** 上端の上と下端の下に取る、数値の高さ 1 つ分の余白。 */
  private static final int NUMBER_ROOM = 20;

  /** 目盛りの上端から下端までの高さ。 */
  private static final int PLOT_HEIGHT = 200;

  /** 日付を書く高さ。 */
  private static final int DATE_ROOM = 24;

  /** 棒と数値のあいだの隙間と、文字の高さ。 */
  private static final int GAP = 4;

  private static final int TEXT_HEIGHT = 12;

  private static final int LABEL_GAP = 6;

  private static final String MINUS = "\u2212";

  /**
   * 目盛りの 1 本です。
   *
   * @param y 線の位置
   * @param textY 数値の位置
   * @param label 数値の文字。マイナスは U+2212 の記号付き
   * @param zero 0 の線のとき true
   */
  public record Tick(int y, int textY, String label, boolean zero) {}

  /**
   * 1 日分の棒です。
   *
   * @param x 棒の左端
   * @param y 棒の上端
   * @param width 棒の幅
   * @param height 棒の高さ。値が 0 なら 0
   * @param centerX 数値と日付の中心
   * @param negative マイナスの棒のとき true。0 の線より下へ伸びる
   * @param valueText 数値の文字。マイナスは U+2212 の記号付き
   * @param valueY 数値の位置。プラスと 0 は棒の上、マイナスは棒の下
   * @param dateText 日付の文字。「12/25」の形
   * @param dateY 日付の位置
   */
  public record Bar(
      int x,
      int y,
      int width,
      int height,
      int centerX,
      boolean negative,
      String valueText,
      int valueY,
      String dateText,
      int dateY) {}

  /** 日付と在庫予定数から、座標の一覧を作ります。日数が少なくても、ある分だけ描きます。 */
  public static StockChart of(List<Day> days) {
    ChartScale scale = ChartScale.of(days.stream().map(Day::balance).toList());
    int range = scale.top() - scale.bottom();
    int plotRight = AXIS_WIDTH + days.size() * PITCH;
    int zeroY = positionOf(0, scale);
    int dateY = NUMBER_ROOM + PLOT_HEIGHT + NUMBER_ROOM + DATE_ROOM - GAP * 2;
    List<Bar> bars = new ArrayList<>();
    for (int i = 0; i < days.size(); i++) {
      Day day = days.get(i);
      bars.add(barOf(day, AXIS_WIDTH + (PITCH - BAR_WIDTH) / 2 + i * PITCH, zeroY, range, dateY));
    }
    List<Tick> ticks =
        scale.ticks().stream()
            .map(value ->
                new Tick(
                    positionOf(value, scale),
                    positionOf(value, scale) + GAP,
                    signed(value),
                    value == 0))
            .toList();
    return new StockChart(
        plotRight + RIGHT_PADDING,
        NUMBER_ROOM + PLOT_HEIGHT + NUMBER_ROOM + DATE_ROOM,
        AXIS_WIDTH,
        plotRight,
        AXIS_WIDTH - LABEL_GAP,
        zeroY,
        ticks,
        bars);
  }

  private static Bar barOf(Day day, int x, int zeroY, int range, int dateY) {
    int balance = day.balance();
    int height =
        balance == 0 ? 0 : Math.max(1, (int) (Math.abs((long) balance) * PLOT_HEIGHT / range));
    boolean negative = balance < 0;
    int y = negative ? zeroY : zeroY - height;
    int valueY = negative ? y + height + TEXT_HEIGHT : y - GAP;
    return new Bar(
        x,
        y,
        BAR_WIDTH,
        height,
        x + BAR_WIDTH / 2,
        negative,
        signed(balance),
        valueY,
        dateOf(day.date()),
        dateY);
  }

  /** 値の縦の位置です。上端が余白の下、下端が描く高さの底になります。 */
  private static int positionOf(int value, ChartScale scale) {
    long range = scale.top() - scale.bottom();
    return NUMBER_ROOM + (int) ((scale.top() - (long) value) * PLOT_HEIGHT / range);
  }

  private static String signed(int value) {
    return value < 0 ? MINUS + -(long) value : String.valueOf(value);
  }

  private static String dateOf(LocalDate date) {
    return date.getMonthValue() + "/" + date.getDayOfMonth();
  }
}
