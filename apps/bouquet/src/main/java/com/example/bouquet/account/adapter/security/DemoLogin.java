package com.example.bouquet.account.adapter.security;

import com.example.bouquet.account.domain.model.account.OtpSecret;
import com.example.bouquet.account.domain.model.account.Totp;
import com.example.bouquet.account.application.AccountService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.Optional;

/**
 * 開発・デモ環境のログインの自動入力
 *
 * <p>有効のとき、ログイン画面にログイン ID とパスワードを、認証コードの画面に現在のコードを入れておく。実データのない
 * 開発・デモ環境だけの例外であり、既定は無効。{@code prod} のプロファイルで有効にすると、起動を止める（NFR-S-10）。
 * ここに置く資格情報は、開発・デモ専用の公開の値で、本番には使わない。
 */
@Component
public class DemoLogin {

    private final Clock clock;
    private final boolean enabled;
    private final String loginId;
    private final String password;
    private final OtpSecret otpSecret;

    private final String shopLoginId;
    private final String shopPassword;

    /** 経営者だけのデモ（顧客のデモのアカウントなし）。 */
    public DemoLogin(Environment environment, Clock clock, boolean enabled, String loginId, String password,
                     String otpSecret) {
        this(environment, clock, enabled, loginId, password, otpSecret, "", "");
    }

    @Autowired
    public DemoLogin(Environment environment, Clock clock,
              @Value("${bouquet.account.demo-login.enabled:false}") boolean enabled,
              @Value("${bouquet.account.demo-login.login-id:}") String loginId,
              @Value("${bouquet.account.demo-login.password:}") String password,
              @Value("${bouquet.account.demo-login.otp-secret:}") String otpSecret,
              @Value("${bouquet.account.demo-login.shop-login-id:}") String shopLoginId,
              @Value("${bouquet.account.demo-login.shop-password:}") String shopPassword) {
        if (enabled && environment.acceptsProfiles(Profiles.of("prod"))) {
            throw new IllegalStateException("prod では、ログインの自動入力（bouquet.account.demo-login）を有効にできません");
        }
        this.clock = clock;
        this.enabled = enabled;
        this.loginId = loginId;
        this.password = password;
        this.otpSecret = new OtpSecret(otpSecret);
        this.shopLoginId = shopLoginId;
        this.shopPassword = shopPassword;
    }

    /** 顧客のデモのアカウントを使えるか。有効で、ログイン ID とパスワードが設定されているとき。 */
    public boolean shopEnabled() {
        return enabled && !shopLoginId.isBlank() && !shopPassword.isBlank();
    }

    public String shopLoginId() {
        return shopLoginId;
    }

    public String shopPassword() {
        return shopPassword;
    }

    /**
     * アカウントに、デモの固定の秘密鍵で認証コードを登録する。登録は 1 つ前の時間枠のコードで行う。同じ枠のコードを使うと、
     * 使用済みとして、入力済みの現在のコードが拒まれる。
     */
    public void enrollOtp(AccountService accounts, long accountId) {
        String code = Totp.code(otpSecret, Totp.stepOf(clock.instant()) - 1, 6);
        accounts.completeOtpEnrollment(accountId, otpSecret.value(), code);
    }

    public boolean enabled() {
        return enabled;
    }

    public String loginId() {
        return loginId;
    }

    public String password() {
        return password;
    }

    String otpSecret() {
        return otpSecret.value();
    }

    public boolean isDemoAccount(String candidate) {
        return enabled && candidate != null
                && (candidate.equals(loginId) || (shopEnabled() && candidate.equals(shopLoginId)));
    }

    /** 現在の時刻の認証コード。無効なら空。 */
    public Optional<String> currentCode() {
        return enabled ? Optional.of(Totp.code(otpSecret, Totp.stepOf(clock.instant()), 6)) : Optional.empty();
    }
}
