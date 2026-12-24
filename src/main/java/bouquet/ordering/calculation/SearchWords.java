package bouquet.ordering.calculation;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Optional;

/** 検索の語の整え（BR34.1）。保存を知らない。語は、記録のどこにも出さない。 */
public final class SearchWords {
  /** 語の最大の長さ。 */
  public static final int MAX_LENGTH = 50;

  private SearchWords() {}

  /** 前後の空白を除き、内側の空白の並びを 1 つにし、長すぎれば切る。空なら空文字。 */
  public static String clean(String word) {
    var stripped = word.strip().replaceAll("\\s+", " ");
    var length = stripped.codePointCount(0, stripped.length());
    return length <= MAX_LENGTH
        ? stripped
        : stripped.substring(0, stripped.offsetByCodePoints(0, MAX_LENGTH));
  }

  /** 注文番号として探す形（大文字小文字と全角半角を問わない）。注文番号の形でなければ空。 */
  public static Optional<String> asOrderNumber(String word) {
    var normalized =
        Normalizer.normalize(word, Normalizer.Form.NFKC).strip().toUpperCase(Locale.ROOT);
    return OrderNumberForm.isValid(normalized) ? Optional.of(normalized) : Optional.empty();
  }

  /** LIKE の記号を、そのままの文字として探すための逃がし。 */
  public static String escapeLike(String word) {
    return word.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
  }
}
