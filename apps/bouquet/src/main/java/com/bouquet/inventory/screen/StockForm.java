package com.bouquet.inventory.screen;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * 選んだ単品の在庫と入荷予定です（S-06）。
 *
 * @param today 操作の初めに求めた今日
 * @param countedOn 最後に数えた日。一度も数えていなければ null
 * @param version 版の番号。記録がなければ 0
 * @param missingToday 数えた日が今日でないとき true（BR24.5）
 * @param lots 入荷日の早い順
 * @param arrivals 数えた日以降の入荷予定。入荷する日の早い順（BR25.3）
 * @param updatedAt 最後に保存した日時。記録がなければ null
 * @param updatedByName 保存したときのスタッフの氏名の写し。記録がなければ null
 */
public record StockForm(
    long itemId,
    LocalDate today,
    LocalDate countedOn,
    int version,
    boolean missingToday,
    List<Lot> lots,
    List<Arrival> arrivals,
    OffsetDateTime updatedAt,
    String updatedByName) {

  public StockForm {
    lots = List.copyOf(lots);
    arrivals = List.copyOf(arrivals);
  }

  /**
   * 入荷日ごとの在庫の行です。
   *
   * @param usableUntil 使える最後の日。保存せず、開くたびに単品の今の品質維持日数で求める（BR24.6）
   */
  public record Lot(LocalDate arrivedOn, int quantity, LocalDate usableUntil) {}

  /**
   * 入荷予定の件です。
   *
   * @param editable 今日以降の件だけ true。今日より前の件は、直せず、消せない（BR25.2）
   */
  public record Arrival(long arrivalId, LocalDate arrivesOn, int quantity, boolean editable) {}
}
