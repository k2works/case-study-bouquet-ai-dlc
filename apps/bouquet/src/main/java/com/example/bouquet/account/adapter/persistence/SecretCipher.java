package com.example.bouquet.account.adapter.persistence;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * 秘密の暗号化（AES-256-GCM）
 *
 * <p>OTP の秘密鍵を保存するときに暗号化する（NFR-S-04）。鍵は設定（環境変数）から渡し、リポジトリに入れない（NFR-S-10）。
 * 暗号文は、ランダムな 12 バイトの IV を先頭に付けた Base64。
 */
@Component
class SecretCipher {

    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final SecretKeySpec key;
    private final SecureRandom random = new SecureRandom();

    /** application.yml の既定の鍵（開発・テスト専用の公開の値）。本番で使うと、秘密鍵が誰でも復号できてしまう。 */
    private static final String PUBLIC_DEFAULT_KEY = "ZGV2LW9ubHktb3RwLWtleS0zMi1ieXRlcy1sb25nISE=";

    SecretCipher(@Value("${bouquet.account.otp-encryption-key}") String base64Key, Environment environment) {
        if (PUBLIC_DEFAULT_KEY.equals(base64Key) && environment.acceptsProfiles(Profiles.of("prod"))) {
            throw new IllegalStateException(
                    "prod では、公開されている既定の OTP 暗号化鍵を使えません。環境変数 OTP_ENCRYPTION_KEY に固有の鍵を渡してください");
        }
        byte[] bytes = Base64.getDecoder().decode(base64Key);
        if (bytes.length != 32) {
            throw new IllegalStateException("bouquet.account.otp-encryption-key は 32 バイト（Base64）にしてください");
        }
        this.key = new SecretKeySpec(bytes, "AES");
    }

    String encrypt(String plain) {
        try {
            byte[] iv = new byte[IV_BYTES];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] encrypted = cipher.doFinal(plain.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(ByteBuffer.allocate(iv.length + encrypted.length)
                    .put(iv).put(encrypted).array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("暗号化に失敗しました", e);
        }
    }

    String decrypt(String encoded) {
        try {
            byte[] all = Base64.getDecoder().decode(encoded);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, all, 0, IV_BYTES));
            return new String(cipher.doFinal(all, IV_BYTES, all.length - IV_BYTES),
                    java.nio.charset.StandardCharsets.UTF_8);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("復号に失敗しました（鍵が違う可能性があります）", e);
        }
    }
}
