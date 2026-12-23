package bouquet.stockplanning;

import org.jspecify.annotations.Nullable;

/** 送信の印の扱い。空の印は、印がないものとして扱う（NFR7.8）。 */
final class SubmissionKeys {
  private SubmissionKeys() {}

  static @Nullable String normalize(@Nullable String key) {
    return key == null || key.isBlank() ? null : key;
  }
}
