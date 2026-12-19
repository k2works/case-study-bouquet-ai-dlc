package com.example.bouquet.staffaccess.infrastructure;

import com.example.bouquet.staffaccess.domain.SessionIds;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import org.springframework.stereotype.Component;

/** 安全な乱数で印を作り、SHA-256 で変換する（SD3）。 */
@Component
public class RandomSessionIds implements SessionIds {

  private static final int SESSION_ID_BYTES = 32;

  private final SecureRandom random = new SecureRandom();

  @Override
  public String create() {
    byte[] bytes = new byte[SESSION_ID_BYTES];
    random.nextBytes(bytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  @Override
  public String hash(String sessionId) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      return HexFormat.of().formatHex(digest.digest(sessionId.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("Java に SHA-256 がありません", e);
    }
  }
}
