package com.example.bouquet.account.adapter.security;

import com.example.bouquet.account.domain.model.account.OtpSecret;
import com.example.bouquet.account.domain.model.account.Totp;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DemoLoginTest {

    private static final String SECRET = "JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP";
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-25T10:00:10Z"), ZoneOffset.UTC);

    private DemoLogin demo(boolean enabled, String... profiles) {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles(profiles);
        return new DemoLogin(env, CLOCK, enabled, "demo-owner", "demo-owner-password", SECRET);
    }

    @Test
    void 無効なら_何も自動入力しない() {
        DemoLogin demo = demo(false, "dev");

        assertThat(demo.enabled()).isFalse();
        assertThat(demo.isDemoAccount("demo-owner")).isFalse();
        assertThat(demo.currentCode()).isEmpty();
    }

    @Test
    void 有効なら_ログインIDとパスワードと現在の認証コードを返す() {
        DemoLogin demo = demo(true, "dev");

        assertThat(demo.enabled()).isTrue();
        assertThat(demo.loginId()).isEqualTo("demo-owner");
        assertThat(demo.password()).isEqualTo("demo-owner-password");
        assertThat(demo.currentCode()).contains(
                Totp.code(new OtpSecret(SECRET), Totp.stepOf(CLOCK.instant()), 6));
    }

    @Test
    void デモのアカウントだけを見分ける() {
        DemoLogin demo = demo(true, "dev");

        assertThat(demo.isDemoAccount("demo-owner")).isTrue();
        assertThat(demo.isDemoAccount("someone-else")).isFalse();
        assertThat(demo.isDemoAccount(null)).isFalse();
    }

    @Test
    void 本番のプロファイルで有効なら_起動を止める() {
        assertThatThrownBy(() -> demo(true, "prod"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("prod");
    }

    @Test
    void 本番のプロファイルでも_無効なら起動できる() {
        assertThat(demo(false, "prod").enabled()).isFalse();
    }
}
