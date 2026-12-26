package com.example.bouquet.account.adapter.persistence;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SecretCipherTest {

    /** application.yml の既定値。開発・テスト専用の公開の値。 */
    private static final String PUBLIC_DEFAULT_KEY = "ZGV2LW9ubHktb3RwLWtleS0zMi1ieXRlcy1sb25nISE=";
    private static final String OTHER_KEY = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";

    private static MockEnvironment env(String... profiles) {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles(profiles);
        return environment;
    }

    @Test
    void 暗号化して復号すると元に戻る() {
        SecretCipher cipher = new SecretCipher(PUBLIC_DEFAULT_KEY, env("dev"));

        assertThat(cipher.decrypt(cipher.encrypt("JBSWY3DPEHPK3PXP"))).isEqualTo("JBSWY3DPEHPK3PXP");
    }

    @Test
    void prod_では_公開された既定の鍵を使うと起動を止める() {
        assertThatThrownBy(() -> new SecretCipher(PUBLIC_DEFAULT_KEY, env("prod")))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("prod");
    }

    @Test
    void prod_でも_別の鍵なら起動できる() {
        assertThat(new SecretCipher(OTHER_KEY, env("prod")).encrypt("x")).isNotBlank();
    }

    @Test
    void 鍵が32バイトでなければ起動を止める() {
        assertThatThrownBy(() -> new SecretCipher("c2hvcnQ=", env("dev"))).isInstanceOf(IllegalStateException.class);
    }
}
