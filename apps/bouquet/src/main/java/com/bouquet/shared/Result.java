package com.bouquet.shared;

import java.util.List;
import java.util.function.Function;

/** 業務の部品の入口が返す結果です（契約 C0）。成功、断り、故障のどれかです。 */
public sealed interface Result<T> {

  /** 成功。 */
  record Ok<T>(T value) implements Result<T> {}

  /**
   * 断り。何も保存していません。
   *
   * @param errors 入力の誤り。INVALID_INPUT のほかでは空
   * @param detail 画面の文章に使う値。個人情報は入れない。なければ null
   */
  record Refused<T>(RefusalReason reason, List<FieldError> errors, String detail)
      implements Result<T> {

    public Refused {
      errors = List.copyOf(errors);
    }
  }

  /** 想定外の故障。原因はログだけに残し、ここには持ちません。 */
  record Failed<T>() implements Result<T> {}

  static <T> Result<T> ok(T value) {
    return new Ok<>(value);
  }

  static <T> Result<T> refused(RefusalReason reason) {
    return new Refused<>(reason, List.of(), null);
  }

  static <T> Result<T> invalid(List<FieldError> errors) {
    return new Refused<>(RefusalReason.INVALID_INPUT, errors, null);
  }

  static <T> Result<T> failed() {
    return new Failed<>();
  }

  /** 成功なら、値を渡して次の処理を動かします。断りと故障は、そのまま返します。 */
  default <R> Result<R> then(Function<? super T, Result<R>> next) {
    return switch (this) {
      case Ok<T>(T value) -> next.apply(value);
      case Refused<T>(RefusalReason reason, List<FieldError> errors, String detail) ->
          new Refused<>(reason, errors, detail);
      case Failed<T>() -> new Failed<>();
    };
  }

  /** 成功なら、値を変えます。 */
  default <R> Result<R> map(Function<? super T, ? extends R> change) {
    return then(value -> ok(change.apply(value)));
  }

  default boolean refusedFor(RefusalReason expected) {
    return this instanceof Refused<T> refused && refused.reason() == expected;
  }
}
