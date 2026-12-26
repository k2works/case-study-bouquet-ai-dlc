package com.bouquet.staffconsole;

import java.util.List;
import java.util.stream.IntStream;

/**
 * 在庫推移のグラフの、縦の幅と目盛りです（BR39.3）。入力だけで決まります。
 *
 * @param top 上端。目盛りの間隔の倍数
 * @param bottom 下端。目盛りの間隔の倍数
 * @param step 目盛りの間隔。1、2、5 に 10 の冪を掛けた値
 */
record ChartScale(int top, int bottom, int step) {

  /** 上端から下端までの区間の数の上限です。 */
  private static final int MAX_INTERVALS = 5;

  /** すべて 0 のときの上端と間隔です。 */
  private static final int FLAT_TOP = 5;

  private static final int[] MANTISSAS = {1, 2, 5};

  /** 14 日分の在庫予定数から、縦の幅を決めます。最大と最小に 0 を含めます。 */
  static ChartScale of(List<Integer> balances) {
    int max = balances.stream().mapToInt(Integer::intValue).max().orElse(0);
    int min = balances.stream().mapToInt(Integer::intValue).min().orElse(0);
    if (max <= 0 && min >= 0) {
      return new ChartScale(FLAT_TOP, 0, FLAT_TOP);
    }
    return fitting(Math.max(max, 0), Math.min(min, 0));
  }

  /** 区間が上限以下になる、最小の間隔を探します。 */
  private static ChartScale fitting(int max, int min) {
    for (long magnitude = 1; ; magnitude *= 10) {
      for (int mantissa : MANTISSAS) {
        int step = (int) (mantissa * magnitude);
        int top = Math.ceilDiv(max, step) * step;
        int bottom = Math.floorDiv(min, step) * step;
        if ((top - bottom) / step <= MAX_INTERVALS) {
          return new ChartScale(top, bottom, step);
        }
      }
    }
  }

  /** 下端から上端まで、間隔ごとの目盛りの数値です。 */
  List<Integer> ticks() {
    return IntStream.rangeClosed(0, (top - bottom) / step)
        .mapToObj(i -> bottom + i * step)
        .toList();
  }
}
