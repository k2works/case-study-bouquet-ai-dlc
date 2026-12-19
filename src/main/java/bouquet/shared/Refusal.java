package bouquet.shared;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 業務の理由で断ったこと（K1）。何も変わっていない。
 *
 * @param reason 取り決めの refusals の名前
 * @param details 画面に示す材料。理由ごとに形が決まる
 * @param nextActions 次にできること
 */
public record Refusal(String reason, @Nullable Object details, List<String> nextActions) {
  /** details は FieldError の並び。 */
  public static final String INVALID_INPUT = "invalid-input";

  public static final String NOT_FOUND = "not-found";

  /** details は Conflict。 */
  public static final String CHANGED_BY_OTHER = "changed-by-other";

  /** 入力の誤りの並び。理由が invalid-input でなければ空。 */
  public List<FieldError> fieldErrors() {
    if (!reason.equals(INVALID_INPUT) || !(details instanceof List<?> errors)) {
      return List.of();
    }
    return errors.stream().map(FieldError.class::cast).toList();
  }
}
