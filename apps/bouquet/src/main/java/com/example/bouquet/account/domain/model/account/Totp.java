package com.example.bouquet.account.domain.model.account;

import org.jmolecules.ddd.annotation.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Optional;

/**
 * TOTP（RFC 6238。HMAC-SHA1、30 秒、6 桁）
 *
 * <p>JDK の HMAC だけで実装する（新しい依存を増やさない）。RFC 付録 B のテストベクトルで正しさを確かめる。
 */
@Service
public final class Totp {

    static final int STEP_SECONDS = 30;
    static final int DIGITS = 6;

    private Totp() {
    }

    /** 時刻が属するステップ。 */
    public static long stepOf(Instant at) {
        return at.getEpochSecond() / STEP_SECONDS;
    }

    /** ステップのコードを、指定の桁数で求める。 */
    public static String code(OtpSecret secret, long step, int digits) {
        try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(secret.bytes(), "HmacSHA1"));
            byte[] hash = mac.doFinal(ByteBuffer.allocate(8).putLong(step).array());
            int offset = hash[hash.length - 1] & 0x0f;
            int binary = ((hash[offset] & 0x7f) << 24) | ((hash[offset + 1] & 0xff) << 16)
                    | ((hash[offset + 2] & 0xff) << 8) | (hash[offset + 3] & 0xff);
            long modulus = 1;
            for (int i = 0; i < digits; i++) {
                modulus *= 10;
            }
            return String.format("%0" + digits + "d", binary % modulus);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA1 を使えません", e);
        }
    }

    /**
     * 入力が、現在のステップと前後 1 ステップのどれかに一致すれば、そのステップを返す。
     * 一致を比較するときは、時間差で推測されないよう定数時間で比べる。
     */
    public static Optional<Long> match(OtpSecret secret, String input, Instant now) {
        if (input == null || !input.matches("[0-9]{" + DIGITS + "}")) {
            return Optional.empty();
        }
        long current = stepOf(now);
        for (long step = current - 1; step <= current + 1; step++) {
            String expected = code(secret, step, DIGITS);
            if (MessageDigest.isEqual(expected.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                    input.getBytes(java.nio.charset.StandardCharsets.UTF_8))) {
                return Optional.of(step);
            }
        }
        return Optional.empty();
    }
}
