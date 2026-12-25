package com.example.bouquet.account.adapter.persistence;

import com.example.bouquet.account.domain.model.DomainViolation;
import com.example.bouquet.account.domain.model.account.Account;
import com.example.bouquet.account.domain.model.account.AccountId;
import com.example.bouquet.account.domain.model.account.AccountRepository;
import com.example.bouquet.account.domain.model.account.LoginId;
import com.example.bouquet.account.domain.model.account.OtpSecret;
import com.example.bouquet.account.domain.model.account.PasswordHash;
import com.example.bouquet.account.domain.model.account.RecoveryCode;
import com.example.bouquet.account.domain.model.account.Role;
import org.jmolecules.architecture.hexagonal.SecondaryAdapter;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

/**
 * アカウントリポジトリの MyBatis 実装
 *
 * <p>OTP の秘密鍵は暗号化して保存する。時刻は UTC で保存する。リカバリコードは、更新のたびに入れ替える。
 */
@Repository
@SecondaryAdapter
public class MyBatisAccountRepository implements AccountRepository {

    private final AccountMapper mapper;
    private final SecretCipher cipher;

    MyBatisAccountRepository(AccountMapper mapper, SecretCipher cipher) {
        this.mapper = mapper;
        this.cipher = cipher;
    }

    @Override
    public Account save(Account account) {
        AccountRow row = new AccountRow();
        row.setLoginId(account.loginId().value());
        row.setPasswordHash(account.passwordHash().value());
        row.setRole(account.role().name());
        try {
            mapper.insert(row);
        } catch (DuplicateKeyException e) {
            throw new DomainViolation("loginId", "このログイン ID はすでに使われています");
        }
        return account.withId(new AccountId(row.getAccountId()));
    }

    @Override
    public void update(Account account) {
        long id = account.id().value();
        AccountRow row = new AccountRow();
        row.setAccountId(id);
        row.setOtpSecretEncrypted(account.otpSecret() == null ? null : cipher.encrypt(account.otpSecret().value()));
        row.setOtpEnabled(account.otpEnabled());
        row.setLastOtpStep(account.lastOtpStep());
        row.setFailedCount(account.failedCount());
        row.setLockedUntil(toLocal(account.lockedUntil()));
        row.setVersion(account.version());
        if (mapper.update(row) != 1) {
            throw new OptimisticLockingFailureException("アカウントが同時に更新されました: " + id);
        }
        mapper.deleteRecoveryCodes(id);
        for (RecoveryCode code : account.recoveryCodes()) {
            mapper.insertRecoveryCode(id, code.hash(), toLocal(code.usedAt()));
        }
    }

    @Override
    public Optional<Account> findById(AccountId id) {
        return Optional.ofNullable(mapper.selectById(id.value())).map(this::toDomain);
    }

    @Override
    public Optional<Account> findByIdForUpdate(AccountId id) {
        return Optional.ofNullable(mapper.selectByIdForUpdate(id.value())).map(this::toDomain);
    }

    @Override
    public Optional<Account> findByLoginIdForUpdate(LoginId loginId) {
        return Optional.ofNullable(mapper.selectByLoginIdForUpdate(loginId.value())).map(this::toDomain);
    }

    @Override
    public Optional<Account> findByLoginId(LoginId loginId) {
        return Optional.ofNullable(mapper.selectByLoginId(loginId.value())).map(this::toDomain);
    }

    @Override
    public List<Account> findAll() {
        return mapper.selectAll().stream().map(this::toDomain).toList();
    }

    @Override
    public boolean existsByLoginId(LoginId loginId) {
        return mapper.countByLoginId(loginId.value()) > 0;
    }

    private Account toDomain(AccountRow row) {
        List<RecoveryCode> codes = mapper.selectRecoveryCodes(row.getAccountId()).stream()
                .map(c -> new RecoveryCode(c.getCodeHash(), toInstant(c.getUsedAt()))).toList();
        OtpSecret secret = row.getOtpSecretEncrypted() == null ? null
                : new OtpSecret(cipher.decrypt(row.getOtpSecretEncrypted()));
        return Account.restore(new AccountId(row.getAccountId()), new LoginId(row.getLoginId()),
                new PasswordHash(row.getPasswordHash()), Role.valueOf(row.getRole()), secret, row.isOtpEnabled(),
                row.getLastOtpStep(), row.getFailedCount(), toInstant(row.getLockedUntil()), codes, row.getVersion());
    }

    static LocalDateTime toLocal(Instant instant) {
        return instant == null ? null : LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    static Instant toInstant(LocalDateTime local) {
        return local == null ? null : local.toInstant(ZoneOffset.UTC);
    }
}
