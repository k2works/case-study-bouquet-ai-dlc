package bouquet.shared;

import java.util.List;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/** 業務の部品の、変更する呼び出しが返すもの（K1）。仕組みの失敗は例外で伝える。 */
public sealed interface Result<T> {

  /** できた。 */
  record Done<T>(T value) implements Result<T> {}

  /** 業務の理由で断った。 */
  record Refused<T>(Refusal refusal) implements Result<T> {}

  static <T> Result<T> done(T value) {
    return new Done<>(value);
  }

  static <T> Result<T> refused(String reason) {
    return refused(reason, null);
  }

  static <T> Result<T> refused(String reason, @Nullable Object details, String... nextActions) {
    return new Refused<>(new Refusal(reason, details, List.of(nextActions)));
  }

  default boolean isDone() {
    return this instanceof Done;
  }

  /** できたときの値。断られていたら、呼び方の誤りとして例外にする。 */
  default T value() {
    return switch (this) {
      case Done<T>(var value) -> value;
      case Refused<T>(var refusal) ->
          throw new IllegalStateException("断られた結果の値を使おうとしました: " + refusal.reason());
    };
  }

  /** 断った理由。できていたら、呼び方の誤りとして例外にする。 */
  default Refusal refusal() {
    return switch (this) {
      case Done<T> done -> throw new IllegalStateException("断られていません。");
      case Refused<T>(var refusal) -> refusal;
    };
  }

  /** できたときだけ次へ進む。 */
  default <R> Result<R> then(Function<T, Result<R>> next) {
    return switch (this) {
      case Done<T>(var value) -> next.apply(value);
      case Refused<T>(var refusal) -> new Refused<>(refusal);
    };
  }
}
