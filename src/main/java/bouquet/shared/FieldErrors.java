package bouquet.shared;

import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** 入力の誤りを、全部の項目について集める（BR1.2）。 */
public final class FieldErrors {
  private final List<FieldError> errors = new ArrayList<>();

  public void add(String field, String message) {
    errors.add(new FieldError(field, message));
  }

  /** 必ず要る、1 行の文字を確かめる。 */
  public void requireText(String field, String value, int max, String messageWhenEmpty) {
    if (value.isEmpty()) {
      add(field, messageWhenEmpty);
    } else if (value.indexOf('\n') >= 0) {
      add(field, "改行を入れないでください。");
    } else {
      limitText(field, value, max);
    }
  }

  /** 文字の長さを確かめる。空でもよく、改行を入れられる。 */
  public void limitText(String field, String value, int max) {
    if (lengthOf(value) > max) {
      add(field, max + "文字までで入れてください。");
    } else if (value.codePoints().anyMatch(c -> c != '\n' && Character.isISOControl(c))) {
      // 保存場所は文字の番号 0 を受け付けない。目に見えないほかの制御の文字も残さない。
      add(field, "使えない文字が入っています。入れ直してください。");
    }
  }

  /** 整数の範囲を確かめる。整数として読めなかった値は null で渡す。 */
  public void requireRange(String field, @Nullable Integer value, int min, int max) {
    if (value == null || value < min || value > max) {
      add(field, "%,d から %,d の整数で入れてください。".formatted(min, max));
    }
  }

  public boolean isEmpty() {
    return errors.isEmpty();
  }

  public <T> Result<T> toResult() {
    return Result.refused(Refusal.INVALID_INPUT, List.copyOf(errors));
  }

  /** 文字の数。絵文字なども 1 文字と数える。 */
  public static int lengthOf(String value) {
    return value.codePointCount(0, value.length());
  }
}
