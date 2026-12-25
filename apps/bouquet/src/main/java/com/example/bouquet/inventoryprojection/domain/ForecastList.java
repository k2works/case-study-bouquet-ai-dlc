package com.example.bouquet.inventoryprojection.domain;

import java.util.Comparator;
import java.util.List;

/**
 * すべての花材の見込み。並べる順番と、絞り込みを決める（BR16.1 から BR16.3）。
 *
 * @param lines 花材を登録した順の並び
 * @param <M> 花材を表すもの。並べ替えでは中を見ない
 */
public record ForecastList<M>(List<Line<M>> lines) {

  /**
   * 花材 1 つ分。
   *
   * @param material 花材
   * @param forecast その花材の見込み
   * @param <M> 花材を表すもの
   */
  public record Line<M>(M material, MaterialForecast forecast) {}

  /** 不足、廃棄、そのほかの順に並べる。絞り込むときは、不足か廃棄のある花材だけを残す。同じまとまりの中は、登録した順のままになる。 */
  public List<Line<M>> arranged(boolean onlyProblems) {
    return lines.stream()
        .filter(line -> !onlyProblems || line.forecast().problem() != Problem.NONE)
        .sorted(Comparator.comparing(line -> line.forecast().problem()))
        .toList();
  }

  /** 在庫が未入力で、期間の中に出庫予定がある花材の数。 */
  public int unenteredWithDemand() {
    return (int) lines.stream().filter(line -> line.forecast().unenteredWithDemand()).count();
  }
}
