package com.example.bouquet.inventoryprojection.domain;

import java.util.List;
import java.util.OptionalLong;

/**
 * 1 つの花材の、今日からの見込み。
 *
 * @param days 日ごとの本数。今日から、日を飛ばさない
 * @param expired 期限切れ。今日より前に廃棄になった本数。在庫が未入力なら空（BR15.1）
 * @param unconfirmed 入荷の確認待ち。日を過ぎても「入荷した」を押していない入荷予定（BR15.2）
 * @param stale 入力が古いか。在庫を最後に入力した日が今日でない（BR15.3）
 * @param lots 内訳に示す入荷分。入荷日の早い順で、同じ日は現在の在庫が先
 */
public record MaterialForecast(
    List<DayForecast> days,
    OptionalLong expired,
    List<Lot> unconfirmed,
    boolean stale,
    List<RemainingLot> lots) {

  Problem problem() {
    if (days.stream().anyMatch(day -> day.shortage().orElse(0) > 0)) {
      return Problem.SHORTAGE;
    }
    return days.stream().anyMatch(day -> day.discard().orElse(0) > 0)
        ? Problem.DISCARD
        : Problem.NONE;
  }

  /** 在庫が未入力なのに、期間の中に出庫予定があるか（BR16.3）。 */
  boolean unenteredWithDemand() {
    return days.stream().anyMatch(day -> day.available().isEmpty() && day.demand() > 0);
  }
}
