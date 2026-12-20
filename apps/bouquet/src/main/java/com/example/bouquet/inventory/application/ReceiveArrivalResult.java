package com.example.bouquet.inventory.application;

import com.example.bouquet.shared.FieldError;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/** 届いた花材を在庫に移す操作の答え（CT7）。 */
public sealed interface ReceiveArrivalResult {

  /**
   * 在庫に移し、予定を消した。在庫に足さなかったときは、在庫は前のまま。
   *
   * @param stock 今の在庫
   * @param plan 今の入荷予定
   */
  record Received(StockView stock, ArrivalPlanView plan) implements ReceiveArrivalResult {}

  /**
   * 在庫を入力したときにもう数えたかの答えが要る。何も変えていない。
   *
   * @param countedAt 在庫を入力した日時
   */
  record CountedAnswerRequired(OffsetDateTime countedAt) implements ReceiveArrivalResult {}

  /** 入荷日か本数に誤りがあり、何も変えていない。 */
  record InvalidInput(List<FieldError> errors) implements ReceiveArrivalResult {}

  /** 在庫が未入力なので、何も変えていない。 */
  record StockNotEntered() implements ReceiveArrivalResult {}

  /** 予定がもうないので、何も変えていない。 */
  record ArrivalGone() implements ReceiveArrivalResult {}

  /**
   * ほかの人が先に変えていたので、何も変えていない。少なくとも片方が入っている。
   *
   * @param stock 在庫が先に変わっていたときの、今の在庫
   * @param plan 入荷予定が先に変わっていたときの、今の入荷予定
   */
  record Conflict(
      Optional<StockSaveResult.Conflict> stock, Optional<ArrivalPlanSaveResult.Conflict> plan)
      implements ReceiveArrivalResult {}

  /** 花材が登録されていないので、何も変えていない。 */
  record MaterialNotFound() implements ReceiveArrivalResult {}
}
