package com.bouquet.inventory.screen;

import java.util.List;

/**
 * 保存の入力です。画面から送られた文字のままで、形は入口が確かめます。
 *
 * @param version 画面を開いたときの版の番号。記録がなければ 0（BR26.2）
 * @param countedOn 数えた日
 * @param lots 入荷日ごとの在庫の行。前の行はすべて、これに置き換わる（BR24.3）
 * @param arrivals 画面に出ていた入荷予定の件と、新しく入れる件。入力にない件は、消さずに残す（BR25.2）
 */
public record StockInput(String version, String countedOn, List<Lot> lots, List<Arrival> arrivals) {

  public StockInput {
    lots = lots == null ? List.of() : lots.stream().toList();
    arrivals = arrivals == null ? List.of() : arrivals.stream().toList();
  }

  /** 入荷日ごとの在庫の行です。 */
  public record Lot(String arrivedOn, String quantity) {}

  /**
   * 入荷予定の件です。
   *
   * @param arrivalId すでにある件の番号。新しい件は空
   * @param delete 「削除する」を選んだ件。新しい件では無視する
   */
  public record Arrival(String arrivalId, String arrivesOn, String quantity, boolean delete) {}
}
