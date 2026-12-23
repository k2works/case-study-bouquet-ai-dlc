package bouquet.purchasing.calculation;

import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.regex.Pattern;

/** 送信ごとの番号の形（NFR3.19）。32 桁の 16 進数で、画面を開くたびに、暗号論的に安全な乱数で決める。 */
public final class SubmissionKeyForm {
  private static final Pattern FORM = Pattern.compile("[0-9a-fA-F]{32}");
  private static final SecureRandom RANDOM = new SecureRandom();

  private SubmissionKeyForm() {}

  public static boolean isValid(String key) {
    return key != null && FORM.matcher(key).matches();
  }

  /** 128 ビットの乱数から作る。連番、時刻、発注番号、単品コードからは作らない。 */
  public static String generate() {
    var bytes = new byte[16];
    RANDOM.nextBytes(bytes);
    return HexFormat.of().formatHex(bytes);
  }
}
