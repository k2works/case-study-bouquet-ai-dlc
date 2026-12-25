package com.example.bouquet.account.domain.model.account;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** TOTP（RFC 6238）。付録 B のテストベクトル（SHA-1、8 桁）で、実装の正しさを確かめる。 */
class TotpTest {

    /** RFC 6238 付録 B の SHA-1 の秘密鍵 "12345678901234567890" を Base32 にしたもの。 */
    private static final OtpSecret RFC_SECRET = new OtpSecret("GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ");

    @Test
    void RFC6238のテストベクトルと一致する() {
        assertThat(Totp.code(RFC_SECRET, 59L / 30, 8)).isEqualTo("94287082");
        assertThat(Totp.code(RFC_SECRET, 1111111109L / 30, 8)).isEqualTo("07081804");
        assertThat(Totp.code(RFC_SECRET, 1111111111L / 30, 8)).isEqualTo("14050471");
        assertThat(Totp.code(RFC_SECRET, 1234567890L / 30, 8)).isEqualTo("89005924");
        assertThat(Totp.code(RFC_SECRET, 2000000000L / 30, 8)).isEqualTo("69279037");
    }

    @Test
    void 認証アプリ向けは6桁で先頭の0を保つ() {
        String code = Totp.code(RFC_SECRET, 1111111109L / 30, 6);
        assertThat(code).hasSize(6).isEqualTo("081804");
    }

    @Test
    void 現在のステップと前後1ステップの入力を受け付け_そのステップを返す() {
        Instant now = Instant.ofEpochSecond(1_000_000_000L);
        long step = Totp.stepOf(now);
        assertThat(Totp.match(RFC_SECRET, Totp.code(RFC_SECRET, step, 6), now)).contains(step);
        assertThat(Totp.match(RFC_SECRET, Totp.code(RFC_SECRET, step - 1, 6), now)).contains(step - 1);
        assertThat(Totp.match(RFC_SECRET, Totp.code(RFC_SECRET, step + 1, 6), now)).contains(step + 1);
    }

    @Test
    void 前後2ステップ以上ずれた入力は受け付けない() {
        Instant now = Instant.ofEpochSecond(1_000_000_000L);
        long step = Totp.stepOf(now);
        assertThat(Totp.match(RFC_SECRET, Totp.code(RFC_SECRET, step - 2, 6), now)).isEqualTo(Optional.empty());
        assertThat(Totp.match(RFC_SECRET, Totp.code(RFC_SECRET, step + 2, 6), now)).isEqualTo(Optional.empty());
    }

    @Test
    void 桁数や文字が不正な入力は受け付けない() {
        Instant now = Instant.ofEpochSecond(1_000_000_000L);
        assertThat(Totp.match(RFC_SECRET, "12345", now)).isEmpty();
        assertThat(Totp.match(RFC_SECRET, "abcdef", now)).isEmpty();
        assertThat(Totp.match(RFC_SECRET, null, now)).isEmpty();
    }

    @Test
    void 生成した秘密鍵は毎回異なり_Base32の32文字である() {
        OtpSecret a = OtpSecret.generate(new java.security.SecureRandom());
        OtpSecret b = OtpSecret.generate(new java.security.SecureRandom());
        assertThat(a.value()).hasSize(32).matches("[A-Z2-7]+");
        assertThat(a).isNotEqualTo(b);
    }
}
