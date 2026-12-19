package com.bouquet.accounts.internal;

import com.bouquet.shared.SetupException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * メールアドレスを、失敗の記録に使う、元に戻せない値に変えます（NFR4.10）。
 *
 * <p>秘密の鍵を混ぜるので、記録だけを見ても、アドレスを当てて確かめることはできません。鍵がなければ、起動せずに止まります（NFR4.11）。
 */
@Component
class EmailKeys {

  static final String SETTING = "BOUQUET_LOGIN_FAILURE_KEY";

  private static final String ALGORITHM = "HmacSHA256";
  private static final int MIN_KEY_BYTES = 32;

  private final SecretKey key;

  EmailKeys(Environment environment) {
    this.key = keyFrom(environment.getProperty(SETTING));
  }

  /** アドレスをそろえてから変えた、16 進の 64 文字です。 */
  String keyOf(String email) {
    try {
      Mac mac = Mac.getInstance(ALGORITHM);
      mac.init(key);
      byte[] changed = mac.doFinal(EmailAddress.normalize(email).getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(changed);
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException(e);
    }
  }

  private static SecretKey keyFrom(String setting) {
    return Optional.ofNullable(setting)
        .flatMap(EmailKeys::decoded)
        .filter(bytes -> bytes.length >= MIN_KEY_BYTES)
        .map(bytes -> new SecretKeySpec(bytes, ALGORITHM))
        .orElseThrow(() ->
            new SetupException(
                "ログインの失敗を記録する鍵の設定がないか、32 バイト以上を Base64 にした値ではありません。"
                    + "手元では `setupDev` をもう一度動かすと足されます。設定の名前："
                    + SETTING));
  }

  /** 読めない理由の文章には値の一部が入るので、理由を捨てて空を返します。 */
  private static Optional<byte[]> decoded(String setting) {
    try {
      return Optional.of(Base64.getDecoder().decode(setting));
    } catch (IllegalArgumentException _) {
      return Optional.empty();
    }
  }
}
