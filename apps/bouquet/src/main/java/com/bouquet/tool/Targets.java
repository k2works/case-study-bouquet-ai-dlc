package com.bouquet.tool;

import com.bouquet.ordering.parts.ErasureTarget;
import com.bouquet.shared.FieldReason;
import com.bouquet.shared.InputCheck;
import java.util.Locale;
import java.util.Optional;

/** 引数の「対象」（recipient、orderer、both）を、消す相手に直します。入れられた値は書き写しません。 */
final class Targets {

  private Targets() {}

  /** 必須の対象です。空か、決まった名前でなければ、誤りにします。 */
  static ErasureTarget required(String field, String text, InputCheck check) {
    if (text.isBlank()) {
      check.reject(field, FieldReason.EMPTY);
      return ErasureTarget.BOTH;
    }
    return parse(text)
        .orElseGet(() -> {
          check.reject(field, FieldReason.FORMAT);
          return ErasureTarget.BOTH;
        });
  }

  /** 省ける対象です。空なら空、決まった名前でなければ誤りにします。 */
  static Optional<ErasureTarget> optional(String field, String text, InputCheck check) {
    if (text.isBlank()) {
      return Optional.empty();
    }
    Optional<ErasureTarget> target = parse(text);
    if (target.isEmpty()) {
      check.reject(field, FieldReason.FORMAT);
    }
    return target;
  }

  private static Optional<ErasureTarget> parse(String text) {
    return switch (text.strip().toLowerCase(Locale.ROOT)) {
      case "recipient" -> Optional.of(ErasureTarget.RECIPIENT);
      case "orderer" -> Optional.of(ErasureTarget.ORDERER);
      case "both" -> Optional.of(ErasureTarget.BOTH);
      default -> Optional.empty();
    };
  }
}
