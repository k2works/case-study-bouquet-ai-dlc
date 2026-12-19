package com.example.bouquet.inventory.application;

import com.example.bouquet.inventory.domain.Stock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * ほかの部品に見せる、1 つの花材の現在の在庫（CT7）。
 *
 * @param materialId 花材の番号
 * @param lots 入荷分。入荷日の早い順。1 つもなければ 0 本
 * @param countedAt 在庫を入力した日時
 * @param version 版の番号
 */
public record StockView(String materialId, List<Lot> lots, OffsetDateTime countedAt, int version) {

  /**
   * 入荷分。
   *
   * @param arrivedOn 入荷日
   * @param quantity 残りの本数
   */
  public record Lot(LocalDate arrivedOn, int quantity) {}

  static StockView of(Stock stock) {
    return new StockView(
        stock.materialId(),
        stock.lots().stream().map(lot -> new Lot(lot.arrivedOn(), lot.quantity())).toList(),
        stock.countedAt(),
        stock.version());
  }
}
