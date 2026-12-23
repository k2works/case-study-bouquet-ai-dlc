package bouquet.stockplanning;

import org.jspecify.annotations.Nullable;

/**
 * 廃棄の記録（K5 の disposeLot の入力）。日付は、記録した日（日本時間）に決まる。
 *
 * @param quantity 1 以上、残り以下。整数として読めなければ null
 * @param readVersion 入荷分を読んだときの版
 * @param submissionKey 送信ごとの印。なければ null（空の文字列は入口で null に直す）
 */
public record Disposal(
    String lotId, @Nullable Integer quantity, int readVersion, @Nullable String submissionKey) {
  public Disposal {
    submissionKey = SubmissionKeys.normalize(submissionKey);
  }
}
