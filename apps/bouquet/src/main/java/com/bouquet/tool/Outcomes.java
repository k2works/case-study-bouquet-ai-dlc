package com.bouquet.tool;

import com.bouquet.shared.FieldError;
import com.bouquet.shared.InputCheck;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import java.util.List;
import java.util.function.Function;

/** 業務の部品の結果を、道具の結果に変えます。入力の誤りは、項目の名前と理由の種類だけを示し、入れられた値は書き写しません（BR30.2）。 */
final class Outcomes {

  private Outcomes() {}

  /** 成功なら onSuccess で結果を作り、断りはそのまま断りに、故障は故障にします。 */
  static <T> Outcome of(Result<T> result, Function<T, Outcome> onSuccess) {
    return switch (result) {
      case Result.Ok<T>(T value) -> onSuccess.apply(value);
      case Result.Refused<T>(RefusalReason reason, List<FieldError> errors, String detail) ->
          refused(reason, errors, detail);
      case Result.Failed<T>() -> throw new IllegalStateException("部品が故障を返しました");
    };
  }

  /** 入力の誤りを、INVALID_INPUT の断りにします。 */
  static Outcome invalid(List<FieldError> errors) {
    return refused(RefusalReason.INVALID_INPUT, errors, null);
  }

  /** ここまでに調べた誤りがあれば断りにします。なければ、next を動かします。 */
  static Outcome unlessInvalid(InputCheck check, java.util.function.Supplier<Outcome> next) {
    return check.errorCount() > 0 ? invalid(check.errors()) : next.get();
  }

  /** 操作の名前や引数の数の誤りを、案内の行つきで断ります。入れられた値は書き写しません。 */
  static Outcome usage(String guide) {
    return new Outcome.Refused(RefusalReason.INVALID_INPUT, List.of(guide), "");
  }

  private static Outcome refused(RefusalReason reason, List<FieldError> errors, String detail) {
    if (reason == RefusalReason.OPEN_ORDER_EXISTS && detail != null) {
      return new Outcome.Refused(reason, List.of("注文番号: " + detail), "orders=" + detail);
    }
    List<String> lines =
        errors.stream().map(error -> "誤り: " + error.field() + " " + error.reason()).toList();
    String fields =
        errors.isEmpty()
            ? ""
            : errors.stream()
                .map(error -> error.field() + ":" + error.reason())
                .collect(java.util.stream.Collectors.joining(",", "fields=[", "]"));
    return new Outcome.Refused(reason, lines, fields);
  }
}
