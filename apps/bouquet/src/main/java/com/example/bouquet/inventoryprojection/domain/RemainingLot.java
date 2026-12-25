package com.example.bouquet.inventoryprojection.domain;

import java.time.LocalDate;

/**
 * 内訳に示す入荷分（BR15.4、BR15.5）。
 *
 * @param planned 入荷予定なら「はい」、現在の在庫なら「いいえ」
 * @param arrivedOn 入荷日
 * @param quantity 現在の在庫は、今日の朝の時点で残っているはずの本数。入荷予定は、その日に入荷する本数の合計
 * @param lastUsableDate 使える最後の日
 */
public record RemainingLot(
    boolean planned, LocalDate arrivedOn, long quantity, LocalDate lastUsableDate) {

  static RemainingLot inStock(Lot lot, int shelfLifeDays) {
    return new RemainingLot(
        false, lot.arrivedOn(), lot.quantity(), lot.lastUsableDate(shelfLifeDays));
  }

  static RemainingLot planned(Lot lot, int shelfLifeDays) {
    return new RemainingLot(
        true, lot.arrivedOn(), lot.quantity(), lot.lastUsableDate(shelfLifeDays));
  }
}
