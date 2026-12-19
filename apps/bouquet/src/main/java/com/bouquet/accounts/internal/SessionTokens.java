package com.bouquet.accounts.internal;

import com.bouquet.shared.SessionToken;
import com.bouquet.shared.UnguessableValue;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** ログインの番号を作り、保存する値に変えます（NFR4.4）。 */
final class SessionTokens {

  private SessionTokens() {}

  /** 推測できない新しい番号を作ります。 */
  static SessionToken issue() {
    return new SessionToken(UnguessableValue.next());
  }

  /** データベースに保存する値です。番号を SHA-256 で変え、16 進の文字にします。 */
  static String idOf(SessionToken token) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      return HexFormat.of()
          .formatHex(digest.digest(token.value().getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 はどの Java にもあります", e);
    }
  }
}
