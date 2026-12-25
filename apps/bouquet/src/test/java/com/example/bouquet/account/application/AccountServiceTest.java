package com.example.bouquet.account.application;

import com.example.bouquet.account.application.AccountService.AccountViolation;
import com.example.bouquet.account.application.AccountService.Check;
import com.example.bouquet.account.application.AccountService.PasswordCheck;
import com.example.bouquet.account.domain.model.account.AccountRepository;
import com.example.bouquet.account.domain.model.account.AuditEvent;
import com.example.bouquet.account.domain.model.account.AuditLog;
import com.example.bouquet.account.domain.model.account.OtpSecret;
import com.example.bouquet.account.domain.model.account.Role;
import com.example.bouquet.account.domain.model.account.Totp;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** アカウントの契約の結合テスト（H2）。実際の bcrypt とリポジトリで、二段階認証の流れを確かめる。 */
@SpringBootTest
@Transactional
class AccountServiceTest {

    private static final String PASSWORD = "correct-horse-1";

    @MockitoBean
    Clock clock;
    @Autowired
    AccountService service;
    @Autowired
    AuditLog audit;
    @Autowired
    AccountRepository repository;

    private Instant now = Instant.parse("2026-06-01T01:00:00Z");

    @BeforeEach
    void setUp() {
        at(now);
    }

    private void at(Instant instant) {
        now = instant;
        org.mockito.Mockito.when(clock.instant()).thenReturn(instant);
        org.mockito.Mockito.when(clock.getZone()).thenReturn(ZoneId.of("UTC"));
    }

    /** OTP を登録済みのアカウントを作り、その秘密鍵を返す。 */
    private OtpSecret enrolled(long id) {
        OtpSecret secret = new OtpSecret(service.beginOtpEnrollment());
        service.completeOtpEnrollment(id, secret.value(), Totp.code(secret, Totp.stepOf(now), 6));
        return secret;
    }

    @Test
    void 得意先のアカウントを登録するとIDが返り_ログインIDから引ける() {
        long id = service.registerCustomer("hana", PASSWORD);
        assertThat(service.findAccountId("hana")).contains(id);
        assertThat(service.findAccountId("nobody")).isEmpty();
        assertThat(service.findAccountId(" ")).isEmpty();
        assertThat(service.otpEnabled(id)).isFalse();
    }

    @Test
    void 違反は契約の違反として返る() {
        service.registerCustomer("hana", PASSWORD);
        assertThatThrownBy(() -> service.registerCustomer("hana", PASSWORD)).isInstanceOf(AccountViolation.class)
                .extracting("field").isEqualTo("loginId");
        assertThatThrownBy(() -> service.registerCustomer("taro", "short-1")).isInstanceOf(AccountViolation.class)
                .extracting("field").isEqualTo("password");
        assertThatThrownBy(() -> service.registerCustomer("a b", PASSWORD)).isInstanceOf(AccountViolation.class)
                .extracting("field").isEqualTo("loginId");
    }

    @Test
    void パスワードが正しければ確認でき_ロールとOTPの登録状況が分かる() {
        long id = service.registerCustomer("hana", PASSWORD);
        PasswordCheck check = service.verifyPassword("hana", PASSWORD);
        assertThat(check.verified()).isTrue();
        assertThat(check.accountId()).isEqualTo(id);
        assertThat(check.role()).isEqualTo(Role.CUSTOMER);
        assertThat(check.otpEnabled()).isFalse();
    }

    @Test
    void 誤り_存在しないログインID_空は区別せず失敗として返る() {
        service.registerCustomer("hana", PASSWORD);
        assertThat(service.verifyPassword("hana", "wrong-password-9")).isEqualTo(PasswordCheckFailed());
        assertThat(service.verifyPassword("nobody", PASSWORD)).isEqualTo(PasswordCheckFailed());
        assertThat(service.verifyPassword("", null)).isEqualTo(PasswordCheckFailed());
    }

    private static PasswordCheck PasswordCheckFailed() {
        return new PasswordCheck(false, null, null, null, false);
    }

    @Test
    void 連続5回の失敗でロックされ_正しいパスワードでも失敗し_15分後に解除される() {
        service.registerCustomer("hana", PASSWORD);
        for (int i = 0; i < 5; i++) {
            service.verifyPassword("hana", "wrong-password-9");
        }
        assertThat(service.verifyPassword("hana", PASSWORD).verified()).isFalse();
        at(now.plusSeconds(15 * 60));
        assertThat(service.verifyPassword("hana", PASSWORD).verified()).isTrue();
    }

    @Test
    void OTPを登録するとリカバリコードが10個発行される() {
        long id = service.registerCustomer("hana", PASSWORD);
        OtpSecret secret = new OtpSecret(service.beginOtpEnrollment());
        List<String> codes = service.completeOtpEnrollment(id, secret.value(), Totp.code(secret, Totp.stepOf(now), 6));
        assertThat(codes).hasSize(10).doesNotHaveDuplicates().allMatch(c -> c.matches("[A-Z2-9]{5}-[A-Z2-9]{5}"));
        assertThat(service.otpEnabled(id)).isTrue();
        // 平文は保存しない
        assertThat(repository.findAll().getFirst().recoveryCodes()).allSatisfy(c ->
                assertThat(codes).noneMatch(plain -> c.hash().contains(plain)));
    }

    @Test
    void 確認の入力が誤っていればOTPは登録されない() {
        long id = service.registerCustomer("hana", PASSWORD);
        String secret = service.beginOtpEnrollment();
        assertThatThrownBy(() -> service.completeOtpEnrollment(id, secret, "000000"))
                .isInstanceOf(AccountViolation.class).extracting("field").isEqualTo("otp");
        assertThat(service.otpEnabled(id)).isFalse();
    }

    @Test
    void OTPが正しければ確認でき_同じOTPは再利用できない() {
        long id = service.registerCustomer("hana", PASSWORD);
        OtpSecret secret = enrolled(id);
        at(now.plusSeconds(60));
        String code = Totp.code(secret, Totp.stepOf(now), 6);
        assertThat(service.verifyOtp(id, code)).isEqualTo(Check.OK);
        assertThat(service.verifyOtp(id, code)).isEqualTo(Check.WRONG);
    }

    @Test
    void OTP未登録のアカウントのOTP確認は未登録として返る() {
        long id = service.registerCustomer("hana", PASSWORD);
        assertThat(service.verifyOtp(id, "123456")).isEqualTo(Check.NOT_ENROLLED);
    }

    @Test
    void リカバリコードは1回だけ使える() {
        long id = service.registerCustomer("hana", PASSWORD);
        OtpSecret secret = new OtpSecret(service.beginOtpEnrollment());
        List<String> codes = service.completeOtpEnrollment(id, secret.value(), Totp.code(secret, Totp.stepOf(now), 6));
        assertThat(service.useRecoveryCode(id, codes.getFirst())).isEqualTo(Check.OK);
        assertThat(service.useRecoveryCode(id, codes.getFirst())).isEqualTo(Check.WRONG);
        assertThat(service.useRecoveryCode(id, codes.get(1))).isEqualTo(Check.OK);
    }

    @Test
    void 経営者のOTPのリセットとロックの解除ができる() {
        long id = service.registerCustomer("hana", PASSWORD);
        enrolled(id);
        for (int i = 0; i < 5; i++) {
            service.verifyPassword("hana", "wrong-password-9");
        }
        service.unlock(id);
        assertThat(service.verifyPassword("hana", PASSWORD).verified()).isTrue();
        service.resetOtp(id);
        assertThat(service.otpEnabled(id)).isFalse();
    }

    @Test
    void 一覧にロールとロック状態が出る() {
        service.registerCustomer("hana", PASSWORD);
        service.register("owner1", PASSWORD, Role.OWNER);
        assertThat(service.list()).extracting(AccountService.AccountSummary::loginId, s -> s.role())
                .containsExactly(org.assertj.core.groups.Tuple.tuple("hana", Role.CUSTOMER),
                        org.assertj.core.groups.Tuple.tuple("owner1", Role.OWNER));
    }

    @Test
    void 監査ログに事象が残り_パスワードやコードの値は含まれない() {
        long id = service.registerCustomer("hana", PASSWORD);
        service.verifyPassword("hana", "wrong-password-9");
        service.verifyPassword("nobody", "secret-typed-by-mistake");
        service.verifyPassword("hana", PASSWORD);
        service.verifyOtp(id, "123456");

        List<AuditLog.Entry> entries = audit.recent(20);
        assertThat(entries).extracting(AuditLog.Entry::event).contains(AuditEvent.ACCOUNT_REGISTERED,
                AuditEvent.PASSWORD_FAILED, AuditEvent.PASSWORD_VERIFIED);
        assertThat(entries.toString()).doesNotContain(PASSWORD).doesNotContain("wrong-password-9")
                .doesNotContain("secret-typed-by-mistake").doesNotContain("nobody");
        assertThat(entries.stream().filter(e -> e.accountId() == null)).hasSize(1);
    }

    @Test
    void ロックの記録は1回だけ残る() {
        service.registerCustomer("hana", PASSWORD);
        for (int i = 0; i < 7; i++) {
            service.verifyPassword("hana", "wrong-password-9");
        }
        assertThat(audit.recent(50).stream().filter(e -> e.event() == AuditEvent.ACCOUNT_LOCKED)).hasSize(1);
    }
}
