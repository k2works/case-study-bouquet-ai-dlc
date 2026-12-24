package bouquet.accounts.calculation;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 得意先の入力の確かめ（BR29.1、BR29.2、NFR13.7）。保存を知らない。Java の標準だけに頼る。
 *
 * <p>文字数は、サロゲートペアを 1 文字と数える（文字の番号で数える）。
 */
public final class CustomerRules {
  /** 氏名の文字数。 */
  public static final int NAME_MIN = 1;

  public static final int NAME_MAX = 50;

  /** メールアドレスの文字数（保存場所の制約と同じ）。 */
  public static final int EMAIL_MIN = 3;

  public static final int EMAIL_MAX = 254;

  /** パスワードの文字数。 */
  public static final int PASSWORD_MIN = 12;

  public static final int PASSWORD_MAX = 64;

  /** 形の確かめは、1 つの @ と、その前後に空でない文字、後ろに 1 つ以上の点があることだけ。 */
  private static final Pattern EMAIL = Pattern.compile("[^\\s@]+@[^\\s@.]+(\\.[^\\s@.]+)+");

  private CustomerRules() {}

  /** 文字数（文字の番号で数える）。 */
  public static int lengthOf(String text) {
    return text.codePointCount(0, text.length());
  }

  /** 氏名が使えるか。1 から 50 文字、改行と制御の文字がない。 */
  public static boolean isValidName(String name) {
    var length = lengthOf(name);
    return length >= NAME_MIN && length <= NAME_MAX && !hasControl(name);
  }

  /** 前後の空白を除き、全角の英数字を半角にし、小文字にそろえる。保存と探すときは、この形だけを使う。 */
  public static String normalizeEmail(String email) {
    return Normalizer.normalize(email, Normalizer.Form.NFKC).strip().toLowerCase(Locale.ROOT);
  }

  /** そろえた後のメールアドレスが使えるか。 */
  public static boolean isValidEmail(String normalized) {
    var length = lengthOf(normalized);
    return length >= EMAIL_MIN
        && length <= EMAIL_MAX
        && !hasControl(normalized)
        && EMAIL.matcher(normalized).matches();
  }

  /** パスワードの長さが使えるか。12 から 64 文字。 */
  public static boolean isValidPasswordLength(String password) {
    var length = lengthOf(password);
    return length >= PASSWORD_MIN && length <= PASSWORD_MAX;
  }

  private static boolean hasControl(String text) {
    return text.codePoints().anyMatch(Character::isISOControl);
  }
}
