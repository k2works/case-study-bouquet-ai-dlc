package com.example.bouquet.account.domain.model.account;

import org.jmolecules.ddd.annotation.ValueObject;

import java.security.SecureRandom;

/** OTP の秘密鍵（Base32、20 バイト = 32 文字）。画面・ログに出さない。 */
@ValueObject
public record OtpSecret(String value) {

    private static final String ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";

    /** 乱数から秘密鍵を作る。 */
    public static OtpSecret generate(SecureRandom random) {
        byte[] bytes = new byte[20];
        random.nextBytes(bytes);
        StringBuilder out = new StringBuilder();
        int buffer = 0;
        int bits = 0;
        for (byte b : bytes) {
            buffer = (buffer << 8) | (b & 0xff);
            bits += 8;
            while (bits >= 5) {
                out.append(ALPHABET.charAt((buffer >> (bits - 5)) & 31));
                bits -= 5;
            }
        }
        return new OtpSecret(out.toString());
    }

    /** Base32 を復号したバイト列。 */
    byte[] bytes() {
        byte[] out = new byte[value.length() * 5 / 8];
        int buffer = 0;
        int bits = 0;
        int index = 0;
        for (char c : value.toCharArray()) {
            buffer = (buffer << 5) | ALPHABET.indexOf(c);
            bits += 5;
            if (bits >= 8) {
                out[index++] = (byte) ((buffer >> (bits - 8)) & 0xff);
                bits -= 8;
            }
        }
        return out;
    }

    @Override
    public String toString() {
        return "OtpSecret[****]";
    }
}
