package com.example.bouquet.account.adapter.persistence;

import com.example.bouquet.account.domain.model.DomainViolation;
import com.example.bouquet.account.domain.model.account.Account;
import com.example.bouquet.account.domain.model.account.AccountRepository;
import com.example.bouquet.account.domain.model.account.AuditEvent;
import com.example.bouquet.account.domain.model.account.AuditLog;
import com.example.bouquet.account.domain.model.account.LoginId;
import com.example.bouquet.account.domain.model.account.OtpSecret;
import com.example.bouquet.account.domain.model.account.PasswordHasher;
import com.example.bouquet.account.domain.model.account.Role;
import com.example.bouquet.account.domain.model.account.Totp;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.boot.test.autoconfigure.MybatisTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 結合テスト（H2。PostgreSQL 互換モード）。V1〜V3 のマイグレーションが適用された DB に対して実行する。 */
@MybatisTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({MyBatisAccountRepository.class, MyBatisAuditLog.class, SecretCipher.class})
class AccountRepositoryTest {

    private static final Instant NOW = Instant.parse("2026-06-01T01:00:00Z");

    @Autowired
    AccountRepository repository;
    @Autowired
    AuditLog audit;
    @Autowired
    JdbcTemplate jdbc;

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

    private Account newAccount(String loginId) {
        return repository.save(Account.register(new LoginId(loginId), "correct-horse-1", Role.CUSTOMER, hasher));
    }

    @Test
    void 保存するとIDが採番され_ログインIDで検索できる() {
        Account saved = newAccount("hana");

        assertThat(saved.id()).isNotNull();
        Account found = repository.findByLoginId(new LoginId("hana")).orElseThrow();
        assertThat(found.id()).isEqualTo(saved.id());
        assertThat(found.role()).isEqualTo(Role.CUSTOMER);
        assertThat(found.otpEnabled()).isFalse();
        assertThat(found.failedCount()).isZero();
        assertThat(repository.existsByLoginId(new LoginId("hana"))).isTrue();
        assertThat(repository.existsByLoginId(new LoginId("nobody"))).isFalse();
    }

    @Test
    void 同じログインIDは保存できない() {
        newAccount("hana");
        assertThatThrownBy(() -> newAccount("hana")).isInstanceOf(DomainViolation.class)
                .extracting("field").isEqualTo("loginId");
    }

    @Test
    void 失敗の回数とロックを保存して復元できる() {
        Account saved = newAccount("hana");
        for (int i = 0; i < 5; i++) {
            saved.verifyPassword("wrong-password-9", hasher, NOW);
        }
        repository.update(saved);

        Account found = repository.findById(saved.id()).orElseThrow();
        assertThat(found.isLocked(NOW)).isTrue();
        assertThat(found.lockedUntil()).isEqualTo(NOW.plusSeconds(15 * 60));
    }

    @Test
    void OTPの秘密鍵は暗号化して保存し_復元できる() {
        Account saved = newAccount("hana");
        OtpSecret secret = new OtpSecret("GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ");
        saved.enrollOtp(secret, Totp.code(secret, Totp.stepOf(NOW), 6), NOW);
        repository.update(saved);

        String stored = jdbc.queryForObject("SELECT otp_secret_encrypted FROM acc_account WHERE login_id = 'hana'",
                String.class);
        assertThat(stored).isNotBlank().doesNotContain(secret.value());
        Account found = repository.findById(saved.id()).orElseThrow();
        assertThat(found.otpEnabled()).isTrue();
        assertThat(found.otpSecret()).isEqualTo(secret);
        assertThat(found.lastOtpStep()).isEqualTo(Totp.stepOf(NOW));
    }

    @Test
    void リカバリコードはハッシュで保存し_使用日時を復元できる() {
        Account saved = newAccount("hana");
        saved.issueRecoveryCodes(List.of("AAAA-1111", "BBBB-2222"), hasher);
        saved.useRecoveryCode("AAAA-1111", hasher, NOW);
        repository.update(saved);

        Account found = repository.findById(saved.id()).orElseThrow();
        assertThat(found.recoveryCodes()).hasSize(2);
        assertThat(found.recoveryCodes().stream().filter(c -> c.isUsed()).count()).isEqualTo(1);
        assertThat(found.recoveryCodes().getFirst().usedAt()).isEqualTo(NOW);
    }

    @Test
    void 古いバージョンでの更新は拒否される() {
        Account saved = newAccount("hana");
        Account first = repository.findById(saved.id()).orElseThrow();
        Account second = repository.findById(saved.id()).orElseThrow();
        first.verifyPassword("wrong-password-9", hasher, NOW);
        repository.update(first);
        second.verifyPassword("wrong-password-9", hasher, NOW);
        assertThatThrownBy(() -> repository.update(second)).isInstanceOf(OptimisticLockingFailureException.class);
    }

    @Test
    void 一覧はログインIDの昇順() {
        newAccount("taro");
        newAccount("hana");
        assertThat(repository.findAll()).extracting(a -> a.loginId().value()).containsExactly("hana", "taro");
    }

    @Test
    void 監査ログは新しい順に読め_アカウント不明も記録できる() {
        Account saved = newAccount("hana");
        audit.record(saved.id().value(), AuditEvent.PASSWORD_VERIFIED, NOW);
        audit.record(null, AuditEvent.PASSWORD_FAILED, NOW.plusSeconds(1));

        assertThat(audit.recent(10)).extracting(AuditLog.Entry::event)
                .containsExactly(AuditEvent.PASSWORD_FAILED, AuditEvent.PASSWORD_VERIFIED);
        assertThat(audit.recent(10).getFirst().accountId()).isNull();
        assertThat(audit.recent(1)).hasSize(1);
    }
}
