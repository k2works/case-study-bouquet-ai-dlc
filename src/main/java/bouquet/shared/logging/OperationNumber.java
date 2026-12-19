package bouquet.shared.logging;

import java.security.SecureRandom;

/** 1 つの要求、または 1 回の命令に付ける番号（NFR10.2）。失敗の画面には「問い合わせ番号」として示す。 */
public final class OperationNumber {
  /** 記録の項目の名前（MDC）。 */
  public static final String KEY = "requestId";

  /** 読み間違えやすい文字を除いたもの。 */
  private static final String LETTERS = "23456789ABCDEFGHJKMNPQRSTUVWXYZ";

  private static final int LENGTH = 10;
  private static final SecureRandom RANDOM = new SecureRandom();

  private OperationNumber() {}

  public static String create() {
    var number = new StringBuilder(LENGTH);
    for (var i = 0; i < LENGTH; i++) {
      number.append(LETTERS.charAt(RANDOM.nextInt(LETTERS.length())));
    }
    return number.toString();
  }
}
