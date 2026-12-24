package com.bouquet.projection.internal;

import java.util.List;

/**
 * 計算の結果です。
 *
 * @param openingBalance 表の最初の日の前日の在庫予定数
 * @param days 今日から 14 日分。数えていなければ空
 * @param daysScanned 計算で走査した日数。計算の量が日数に比例することの確かめに使う
 */
record Projection(int openingBalance, List<ProjectionDay> days, int daysScanned) {

  Projection {
    days = List.copyOf(days);
  }

  static Projection empty() {
    return new Projection(0, List.of(), 0);
  }
}
