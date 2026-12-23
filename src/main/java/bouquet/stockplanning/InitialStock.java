package bouquet.stockplanning;

import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/**
 * 使い始めの在庫の登録（K5 の registerInitialStock の入力）。1 回に 1 単品。
 *
 * @param arrivalDate 入荷日。日付として読めなければ null
 * @param quantity 本数。整数として読めなければ null
 */
public record InitialStock(
    String itemCode,
    @Nullable LocalDate arrivalDate,
    @Nullable Integer quantity,
    @Nullable String submissionKey) {
  public InitialStock {
    submissionKey = SubmissionKeys.normalize(submissionKey);
  }
}
