package com.example.bouquet.inventory.application;

import com.example.bouquet.shared.FieldError;
import java.util.List;

/** 入荷予定の保存の答え（CT7）。 */
public sealed interface ArrivalPlanSaveResult {

  /** 置き換えた。 */
  record Saved(ArrivalPlanView plan) implements ArrivalPlanSaveResult {}

  /** 行に誤りがあり、何も変えていない。 */
  record InvalidInput(List<FieldError> errors) implements ArrivalPlanSaveResult {}

  /**
   * ほかの人が先に変えていたので、何も変えていない。
   *
   * @param current 今の入荷予定。先の変更が保存された日時も入っている
   */
  record Conflict(ArrivalPlanView current) implements ArrivalPlanSaveResult {}

  /** 花材が登録されていないので、何も変えていない。 */
  record MaterialNotFound() implements ArrivalPlanSaveResult {}
}
