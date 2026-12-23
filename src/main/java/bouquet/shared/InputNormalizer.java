package bouquet.shared;

import java.util.Locale;
import org.jspecify.annotations.Nullable;

/** 入力の形をそろえる（BR1.1）。画面と命令は、業務の部品を呼ぶ前に必ずここを通す。パスワードは通さない。 */
public final class InputNormalizer {
  private static final int FULL_WIDTH_OFFSET = '！' - '!';

  private InputNormalizer() {}

  /** 名称などの文字。前後の空白を除き、改行を 1 文字にそろえる。 */
  public static String text(@Nullable String input) {
    return input == null ? "" : input.replace("\r\n", "\n").replace('\r', '\n').strip();
  }

  /** 単品コードと商品コード。半角の大文字に直す。 */
  public static String code(@Nullable String input) {
    return halfWidth(text(input)).toUpperCase(Locale.ROOT);
  }

  /** 担当者 ID。半角の小文字に直す。 */
  public static String staffId(@Nullable String input) {
    return halfWidth(text(input)).toLowerCase(Locale.ROOT);
  }

  /** 電話番号。半角に直し、ハイフンの位置は入れたままとする（BR10.1）。 */
  public static String phoneNumber(@Nullable String input) {
    return halfWidth(text(input));
  }

  /** 整数。整数として読めなければ null を返し、範囲の確かめで断れるようにする。 */
  public static @Nullable Integer integer(@Nullable String input) {
    var digits = halfWidth(text(input));
    if (!digits.matches("-?[0-9]{1,9}")) {
      return null;
    }
    return Integer.valueOf(digits);
  }

  private static String halfWidth(String input) {
    var result = new StringBuilder(input.length());
    for (var i = 0; i < input.length(); i++) {
      result.append(halfWidth(input.charAt(i)));
    }
    return result.toString();
  }

  private static char halfWidth(char c) {
    var isFullWidthAlphanumeric =
        (c >= '０' && c <= '９') || (c >= 'Ａ' && c <= 'Ｚ') || (c >= 'ａ' && c <= 'ｚ');
    if (isFullWidthAlphanumeric) {
      return (char) (c - FULL_WIDTH_OFFSET);
    }
    return switch (c) {
      // 全角のハイフンと、見た目が同じで番号の違うハイフン、引き算の記号。
      case '－', '\u2010', '\u2011', '\u2212' -> '-';
      default -> c;
    };
  }
}
