package bouquet.ordering.calculation;

/** 結束と出荷できずの、状態と日付の確かめの結果（BR40.3、BR42.1）。 */
public enum BundleOutcome {
  /** してよい。 */
  OK,
  /** 受付済みではない。 */
  NOT_ACCEPTED,
  /** 出荷日を過ぎている（結束のとき）。 */
  DATE_PASSED,
  /** 出荷日がまだ来ていない。 */
  NOT_YET
}
