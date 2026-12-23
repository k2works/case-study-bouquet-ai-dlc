package bouquet.stockplanning;

import org.jspecify.annotations.Nullable;

/**
 * 在庫数の修正（K5 の correctLot の入力）。残りを、数え直した本数に直す。
 *
 * @param quantity 新しい本数。整数として読めなければ null
 * @param reason 選ばれていなければ null
 * @param readVersion 入荷分を読んだときの版
 */
public record Correction(
    String lotId,
    @Nullable Integer quantity,
    @Nullable Reason reason,
    int readVersion,
    @Nullable String submissionKey) {

  public Correction {
    submissionKey = SubmissionKeys.normalize(submissionKey);
  }

  /** 直す理由。 */
  public enum Reason {
    /** 傷み。減らすだけ。 */
    DAMAGED,
    /** 数え違い。増やしても減らしてもよい。 */
    MISCOUNTED
  }
}
