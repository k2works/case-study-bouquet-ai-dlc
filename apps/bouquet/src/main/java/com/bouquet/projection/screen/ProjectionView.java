package com.bouquet.projection.screen;

import java.time.LocalDate;
import java.util.List;

/**
 * 1 つの単品の在庫推移です（契約 C7）。
 *
 * @param arrivesOnIfOrderedToday 今日発注した場合の入荷日。表示だけで、発注の操作はない（BR28.10）
 * @param countedOn もとにした在庫を数えた日。一度も数えていなければ null で、days は空
 * @param basedOnEarlierCount 数えた日が今日でないとき true（BR28.7）
 * @param openingBalance 表の最初の日の前日の在庫予定数
 * @param days 今日から 14 日分
 * @param shortageDates 足りなくなる日。表の上のまとめに使う
 * @param wasteDates 廃棄が出る日。表の上のまとめに使う
 */
public record ProjectionView(
    long itemId,
    String itemName,
    int purchaseUnit,
    int leadTimeDays,
    LocalDate arrivesOnIfOrderedToday,
    LocalDate countedOn,
    boolean basedOnEarlierCount,
    int openingBalance,
    List<Day> days,
    List<LocalDate> shortageDates,
    List<LocalDate> wasteDates) {

  public ProjectionView {
    days = List.copyOf(days);
    shortageDates = List.copyOf(shortageDates);
    wasteDates = List.copyOf(wasteDates);
  }

  /**
   * 1 日分です。どの日も balance は、前日の balance + inbound - outbound - waste です。
   *
   * @param balance 在庫予定数。マイナスがある
   * @param shortage 足りない数量。足りていれば 0
   */
  public record Day(
      LocalDate date, int inbound, int outbound, int waste, int balance, int shortage) {}
}
