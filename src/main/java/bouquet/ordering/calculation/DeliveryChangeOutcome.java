package bouquet.ordering.calculation;

/** 届け日を変えられるかを調べた結果の種類（BR36.1、BR36.2）。拒みではない。確定の拒みとの対応は {@link DeliveryChangeRules#refusalOf}。 */
public enum DeliveryChangeOutcome {
  /** 変更できる。 */
  CHANGEABLE,
  /** 材料が間に合わず、変更できない。 */
  NOT_CHANGEABLE,
  /** 新しい届け日が範囲の外。 */
  OUT_OF_RANGE,
  /** 今の届け日と同じ日。 */
  SAME_DATE,
  /** 受付済みでない。 */
  NOT_ACCEPTED
}
