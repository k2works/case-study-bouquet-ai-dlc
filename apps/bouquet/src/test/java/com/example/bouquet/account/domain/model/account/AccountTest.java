package com.example.bouquet.account.domain.model.account;

import com.example.bouquet.account.domain.model.DomainViolation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AccountTest {

    private static final String PASSWORD = "correct-horse-1";
    private static final Instant NOW = Instant.parse("2026-06-01T01:00:00Z");

    /** テスト用の簡易ハッシュ（本物の bcrypt はアダプターが持つ）。 */
    private final PasswordHasher hasher = new PasswordHasher() {
        @Override
        public String hash(String raw) {
            return "h:" + raw;
        }

        @Override
        public boolean matches(String raw, String hash) {
            return hash.equals("h:" + raw);
        }
    };

    private Account account;
    private OtpSecret secret;

    @BeforeEach
    void setUp() {
        secret = new OtpSecret("GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ");
        account = Account.register(new LoginId("hana"), PASSWORD, Role.CUSTOMER, hasher);
        account.enrollOtp(secret, Totp.code(secret, Totp.stepOf(NOW), 6), NOW);
    }

    private String otpAt(Instant at) {
        return Totp.code(secret, Totp.stepOf(at), 6);
    }

    // ---- 登録 ----

    @Test
    void 登録するとパスワードはハッシュで持ち_生の値を持たない() {
        Account fresh = Account.register(new LoginId("taro"), PASSWORD, Role.CUSTOMER, hasher);
        assertThat(fresh.passwordHash().value()).isEqualTo("h:" + PASSWORD).doesNotContain("raw");
        assertThat(fresh.toString()).doesNotContain(PASSWORD);
        assertThat(fresh.otpEnabled()).isFalse();
    }

    @Test
    void 短いパスワードは登録できない() {
        assertThatThrownBy(() -> Account.register(new LoginId("taro"), "short-1", Role.CUSTOMER, hasher))
                .isInstanceOf(DomainViolation.class).extracting("field").isEqualTo("password");
    }

    @Test
    void 同じ文字だけのパスワードは登録できない() {
        assertThatThrownBy(() -> Account.register(new LoginId("taro"), "aaaaaaaaaaaa", Role.CUSTOMER, hasher))
                .isInstanceOf(DomainViolation.class).extracting("field").isEqualTo("password");
    }

    @Test
    void ログインIDと同じパスワードは登録できない() {
        assertThatThrownBy(() -> Account.register(new LoginId("hanahanahana"), "hanahanahana", Role.CUSTOMER, hasher))
                .isInstanceOf(DomainViolation.class).extracting("field").isEqualTo("password");
    }

    @Test
    void ちょうど12文字のパスワードは登録できる() {
        assertThat(Account.register(new LoginId("taro"), "abcdefghij1k", Role.CUSTOMER, hasher)).isNotNull();
    }

    @Test
    void ログインIDは3文字以上で使える文字に限る() {
        assertThatThrownBy(() -> new LoginId("ab")).isInstanceOf(DomainViolation.class);
        assertThatThrownBy(() -> new LoginId("a b c")).isInstanceOf(DomainViolation.class);
        assertThatThrownBy(() -> new LoginId(" ")).isInstanceOf(DomainViolation.class);
        assertThat(new LoginId("abc").value()).isEqualTo("abc");
    }

    // ---- パスワードの確認とロック ----

    @Test
    void 正しいパスワードは確認できる() {
        assertThat(account.verifyPassword(PASSWORD, hasher, NOW)).isEqualTo(Account.PasswordResult.OK);
    }

    @Test
    void 誤ったパスワードは失敗として数える() {
        assertThat(account.verifyPassword("wrong-password-9", hasher, NOW)).isEqualTo(Account.PasswordResult.WRONG);
        assertThat(account.failedCount()).isEqualTo(1);
    }

    @Test
    void 連続5回失敗するとロックされ_ロック中は正しいパスワードでも確認できない() {
        for (int i = 0; i < 4; i++) {
            assertThat(account.verifyPassword("wrong-password-9", hasher, NOW)).isEqualTo(Account.PasswordResult.WRONG);
        }
        assertThat(account.isLocked(NOW)).isFalse();
        account.verifyPassword("wrong-password-9", hasher, NOW);
        assertThat(account.isLocked(NOW)).isTrue();
        assertThat(account.verifyPassword(PASSWORD, hasher, NOW)).isEqualTo(Account.PasswordResult.LOCKED);
    }

    @Test
    void ロックは15分ちょうどで解除される() {
        for (int i = 0; i < 5; i++) {
            account.verifyPassword("wrong-password-9", hasher, NOW);
        }
        assertThat(account.isLocked(NOW.plus(Duration.ofMinutes(15)).minusSeconds(1))).isTrue();
        assertThat(account.isLocked(NOW.plus(Duration.ofMinutes(15)))).isFalse();
        assertThat(account.verifyPassword(PASSWORD, hasher, NOW.plus(Duration.ofMinutes(15))))
                .isEqualTo(Account.PasswordResult.OK);
    }

    @Test
    void 連続4回の失敗の後に認証に成功すると失敗の回数は戻る() {
        for (int i = 0; i < 4; i++) {
            account.verifyPassword("wrong-password-9", hasher, NOW);
        }
        // 登録で使った時間枠の OTP は再利用になるため、次の枠の OTP を使う
        Instant next = NOW.plusSeconds(30);
        assertThat(account.verifyOtp(otpAt(next), next)).isEqualTo(Account.OtpResult.OK);
        assertThat(account.failedCount()).isZero();
        // 回数が戻っているので、続けて 4 回失敗してもロックされない
        for (int i = 0; i < 4; i++) {
            account.verifyPassword("wrong-password-9", hasher, next);
        }
        assertThat(account.isLocked(next)).isFalse();
    }

    // ---- OTP ----

    @Test
    void 正しいOTPは確認できる() {
        assertThat(account.verifyOtp(otpAt(NOW.plusSeconds(60)), NOW.plusSeconds(60)))
                .isEqualTo(Account.OtpResult.OK);
    }

    @Test
    void 誤ったOTPは失敗として数える() {
        assertThat(account.verifyOtp("000000", NOW.plusSeconds(60)).name()).isIn("WRONG");
        assertThat(account.failedCount()).isEqualTo(1);
    }

    @Test
    void 同じステップのOTPは2回使えない() {
        Instant later = NOW.plusSeconds(120);
        String code = otpAt(later);
        assertThat(account.verifyOtp(code, later)).isEqualTo(Account.OtpResult.OK);
        assertThat(account.verifyOtp(code, later)).isEqualTo(Account.OtpResult.WRONG);
    }

    @Test
    void 使ったより古いステップのOTPも受け付けない() {
        Instant later = NOW.plusSeconds(120);
        account.verifyOtp(otpAt(later), later);
        assertThat(account.verifyOtp(otpAt(later.minusSeconds(30)), later)).isEqualTo(Account.OtpResult.WRONG);
    }

    @Test
    void 登録の確認に使ったOTPは再利用できない() {
        assertThat(account.verifyOtp(otpAt(NOW), NOW)).isEqualTo(Account.OtpResult.WRONG);
    }

    @Test
    void OTP未登録のアカウントはOTPを確認できない() {
        Account fresh = Account.register(new LoginId("taro"), PASSWORD, Role.CUSTOMER, hasher);
        assertThat(fresh.verifyOtp("123456", NOW)).isEqualTo(Account.OtpResult.NOT_ENROLLED);
    }

    @Test
    void ロック中はOTPを確認できない() {
        for (int i = 0; i < 5; i++) {
            account.verifyPassword("wrong-password-9", hasher, NOW);
        }
        assertThat(account.verifyOtp(otpAt(NOW.plusSeconds(60)), NOW.plusSeconds(60)))
                .isEqualTo(Account.OtpResult.LOCKED);
    }

    @Test
    void OTPの登録は確認の入力が正しいときだけ有効になる() {
        Account fresh = Account.register(new LoginId("taro"), PASSWORD, Role.CUSTOMER, hasher);
        assertThatThrownBy(() -> fresh.enrollOtp(secret, "000000", NOW))
                .isInstanceOf(DomainViolation.class).extracting("field").isEqualTo("otp");
        assertThat(fresh.otpEnabled()).isFalse();
        fresh.enrollOtp(secret, otpAt(NOW), NOW);
        assertThat(fresh.otpEnabled()).isTrue();
    }

    @Test
    void OTPが登録済みのアカウントに別の秘密鍵を登録できない() {
        assertThatThrownBy(() -> account.enrollOtp(OtpSecret.generate(new java.security.SecureRandom()), "123456", NOW))
                .isInstanceOf(DomainViolation.class);
    }

    // ---- リカバリコード ----

    @Test
    void リカバリコードは1回しか使えない() {
        account.issueRecoveryCodes(List.of("AAAA-1111", "BBBB-2222"), hasher);
        assertThat(account.useRecoveryCode("AAAA-1111", hasher, NOW)).isEqualTo(Account.RecoveryResult.OK);
        assertThat(account.useRecoveryCode("AAAA-1111", hasher, NOW)).isEqualTo(Account.RecoveryResult.WRONG);
        assertThat(account.useRecoveryCode("BBBB-2222", hasher, NOW)).isEqualTo(Account.RecoveryResult.OK);
    }

    @Test
    void 誤ったリカバリコードは失敗として数える() {
        account.issueRecoveryCodes(List.of("AAAA-1111"), hasher);
        assertThat(account.useRecoveryCode("ZZZZ-9999", hasher, NOW)).isEqualTo(Account.RecoveryResult.WRONG);
        assertThat(account.failedCount()).isEqualTo(1);
    }

    @Test
    void リカバリコードの再発行は以前のコードを無効にする() {
        account.issueRecoveryCodes(List.of("AAAA-1111"), hasher);
        account.issueRecoveryCodes(List.of("CCCC-3333"), hasher);
        assertThat(account.useRecoveryCode("AAAA-1111", hasher, NOW)).isEqualTo(Account.RecoveryResult.WRONG);
        assertThat(account.useRecoveryCode("CCCC-3333", hasher, NOW)).isEqualTo(Account.RecoveryResult.OK);
    }

    @Test
    void ロック中はリカバリコードも使えない() {
        account.issueRecoveryCodes(List.of("AAAA-1111"), hasher);
        for (int i = 0; i < 5; i++) {
            account.verifyPassword("wrong-password-9", hasher, NOW);
        }
        assertThat(account.useRecoveryCode("AAAA-1111", hasher, NOW)).isEqualTo(Account.RecoveryResult.LOCKED);
    }

    @Test
    void リカバリコードは平文を持たない() {
        account.issueRecoveryCodes(List.of("AAAA-1111"), hasher);
        assertThat(account.recoveryCodes()).singleElement().satisfies(code -> {
            assertThat(code.hash()).isEqualTo(hasher.hash("AAAA-1111"));
            assertThat(code.toString()).doesNotContain("AAAA-1111");
        });
    }

    // ---- 管理者の操作 ----

    @Test
    void OTPのリセットで秘密鍵とリカバリコードが消え_再登録が必要になる() {
        account.issueRecoveryCodes(List.of("AAAA-1111"), hasher);
        account.resetOtp();
        assertThat(account.otpEnabled()).isFalse();
        assertThat(account.otpSecret()).isNull();
        assertThat(account.recoveryCodes()).isEmpty();
    }

    @Test
    void ロックの解除で失敗の回数とロックが消える() {
        for (int i = 0; i < 5; i++) {
            account.verifyPassword("wrong-password-9", hasher, NOW);
        }
        account.unlock();
        assertThat(account.isLocked(NOW)).isFalse();
        assertThat(account.failedCount()).isZero();
    }

    @Test
    void ロールは5種類ある() {
        assertThat(Role.values()).extracting(Enum::name)
                .containsExactly("ORDER_STAFF", "PROCUREMENT_STAFF", "FLORIST", "OWNER", "CUSTOMER");
        assertThat(Role.CUSTOMER.isStaff()).isFalse();
        assertThat(Role.OWNER.isStaff()).isTrue();
    }
}
