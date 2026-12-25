package com.example.bouquet.shared;

import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/** 同じ注文の送り直しを見分ける印。ほかの人が推測できないように、安全な乱数で作る（BR4.1）。 */
@Component
public class SubmissionKeys {

  private static final int KEY_BYTES = 16;
  private static final Pattern KEY = Pattern.compile("[0-9a-f]{32}");

  private final SecureRandom random = new SecureRandom();

  public String create() {
    byte[] bytes = new byte[KEY_BYTES];
    random.nextBytes(bytes);
    return HexFormat.of().formatHex(bytes);
  }

  /** ここで作った印の形をしているか。 */
  public static boolean isWellFormed(String key) {
    return KEY.matcher(key).matches();
  }
}
