package com.example.bouquet.inventory.application;

import com.example.bouquet.shared.FieldError;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/** 現在の在庫の保存の答え（CT7）。 */
public sealed interface StockSaveResult {

  /** 入れ替えた。 */
  record Saved(StockView stock) implements StockSaveResult {}

  /** 行に誤りがあり、何も変えていない。 */
  record InvalidInput(List<FieldError> errors) implements StockSaveResult {}

  /**
   * ほかの人が先に変えていたので、何も変えていない。
   *
   * @param current 今の在庫。未入力なら空
   * @param changedAt 先の変更が保存された日時。未入力なら空
   */
  record Conflict(Optional<StockView> current, Optional<OffsetDateTime> changedAt)
      implements StockSaveResult {}

  /** 花材が登録されていないので、何も変えていない。 */
  record MaterialNotFound() implements StockSaveResult {}
}
