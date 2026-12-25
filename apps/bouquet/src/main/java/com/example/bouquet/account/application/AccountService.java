package com.example.bouquet.account.application;

import com.example.bouquet.account.domain.model.DomainViolation;
import com.example.bouquet.account.domain.model.account.Account;
import com.example.bouquet.account.domain.model.account.AccountId;
import com.example.bouquet.account.domain.model.account.AccountRepository;
import com.example.bouquet.account.domain.model.account.AuditEvent;
import com.example.bouquet.account.domain.model.account.AuditLog;
import com.example.bouquet.account.domain.model.account.LoginId;
import com.example.bouquet.account.domain.model.account.OtpSecret;
import com.example.bouquet.account.domain.model.account.PasswordHasher;
import com.example.bouquet.account.domain.model.account.Role;
import org.jmolecules.architecture.hexagonal.PrimaryPort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * アカウントの契約
 *
 * <p>アカウントの登録と、パスワード・OTP・リカバリコードによる二段階認証の確認を提供する。
 * 他の Unit には、ドメインの型を見せず、この層の値だけを渡す。業務ルール違反は {@link AccountViolation}。
 * 認証の失敗は例外にせず結果で返す（失敗の回数を保存するため、ロールバックしない）。
 */
@Service
@Transactional
@PrimaryPort
public class AccountService {

    static final int RECOVERY_CODE_COUNT = 10;
    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    /** 契約が呼び出し元に返す業務ルール違反。どの項目かを {@link #field()} で示す。 */
    public static class AccountViolation extends RuntimeException {

        private final String field;

        public AccountViolation(String field, String message) {
            super(message);
            this.field = field;
        }

        public String field() {
            return field;
        }
    }

    /** パスワードの確認の結果。失敗の理由（誤り・ロック・存在しない）は、呼び出し元に区別させない。 */
    public record PasswordCheck(boolean verified, Long accountId, String loginId, Role role, boolean otpEnabled) {
        static PasswordCheck failed() {
            return new PasswordCheck(false, null, null, null, false);
        }
    }

    /** OTP・リカバリコードの確認の結果。 */
    public enum Check { OK, WRONG, LOCKED, NOT_ENROLLED }

    /** 一覧用の要約。 */
    public record AccountSummary(long accountId, String loginId, Role role, boolean otpEnabled, boolean locked) {
    }

    private final AccountRepository accounts;
    private final AuditLog audit;
    private final PasswordHasher hasher;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();
    /** 存在しないログイン ID でも、ハッシュの照合にかかる時間を揃えるための値。 */
    private final String dummyHash;

    public AccountService(AccountRepository accounts, AuditLog audit, PasswordHasher hasher, Clock clock) {
        this.accounts = accounts;
        this.audit = audit;
        this.hasher = hasher;
        this.clock = clock;
        this.dummyHash = hasher.hash("dummy-password-for-timing");
    }

    /** 得意先のアカウントを登録し、アカウント ID を返す。OTP は初回のログインで登録する。 */
    public long registerCustomer(String loginId, String rawPassword) {
        return register(loginId, rawPassword, Role.CUSTOMER);
    }

    /** アカウントを登録し、アカウント ID を返す（スタッフのアカウントは経営者が作る）。 */
    public long register(String loginId, String rawPassword, Role role) {
        try {
            Account saved = accounts.save(Account.register(new LoginId(loginId), rawPassword, role, hasher));
            audit.record(saved.id().value(), AuditEvent.ACCOUNT_REGISTERED, now());
            return saved.id().value();
        } catch (DomainViolation e) {
            throw new AccountViolation(e.field(), e.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public Optional<Long> findAccountId(String loginId) {
        try {
            return accounts.findByLoginId(new LoginId(loginId)).map(a -> a.id().value());
        } catch (DomainViolation e) {
            return Optional.empty();
        }
    }

    @Transactional(readOnly = true)
    public boolean otpEnabled(long accountId) {
        return load(accountId).otpEnabled();
    }

    @Transactional(readOnly = true)
    public Optional<PasswordCheck> describe(long accountId) {
        return accounts.findById(new AccountId(accountId))
                .map(a -> new PasswordCheck(true, a.id().value(), a.loginId().value(), a.role(), a.otpEnabled()));
    }

    /** パスワードを確認する（1 段階目）。誤り・ロック・存在しないログイン ID は、区別せず失敗として返す。 */
    public PasswordCheck verifyPassword(String loginId, String rawPassword) {
        Instant now = now();
        Optional<Account> found = findForUpdate(loginId);
        if (found.isEmpty()) {
            hasher.matches(rawPassword == null ? "" : rawPassword, dummyHash);
            audit.record(null, AuditEvent.PASSWORD_FAILED, now);
            return PasswordCheck.failed();
        }
        Account account = found.get();
        boolean wasLocked = account.isLocked(now);
        Account.PasswordResult result = account.verifyPassword(rawPassword, hasher, now);
        accounts.update(account);
        long id = account.id().value();
        if (result == Account.PasswordResult.OK) {
            audit.record(id, AuditEvent.PASSWORD_VERIFIED, now);
            return new PasswordCheck(true, id, account.loginId().value(), account.role(), account.otpEnabled());
        }
        audit.record(id, AuditEvent.PASSWORD_FAILED, now);
        if (!wasLocked && account.isLocked(now)) {
            audit.record(id, AuditEvent.ACCOUNT_LOCKED, now);
        }
        return PasswordCheck.failed();
    }

    /** OTP を確認する（2 段階目）。 */
    public Check verifyOtp(long accountId, String code) {
        Instant now = now();
        Account account = loadForUpdate(accountId);
        boolean wasLocked = account.isLocked(now);
        Account.OtpResult result = account.verifyOtp(code, now);
        accounts.update(account);
        switch (result) {
            case OK -> audit.record(accountId, AuditEvent.OTP_VERIFIED, now);
            case WRONG -> {
                audit.record(accountId, AuditEvent.OTP_FAILED, now);
                recordLockIfNew(account, wasLocked, now);
            }
            default -> { }
        }
        return Check.valueOf(result.name());
    }

    /** リカバリコードで認証する（認証アプリが使えないとき）。 */
    public Check useRecoveryCode(long accountId, String code) {
        Instant now = now();
        Account account = loadForUpdate(accountId);
        boolean wasLocked = account.isLocked(now);
        Account.RecoveryResult result = account.useRecoveryCode(code, hasher, now);
        accounts.update(account);
        switch (result) {
            case OK -> audit.record(accountId, AuditEvent.RECOVERY_CODE_USED, now);
            case WRONG -> {
                audit.record(accountId, AuditEvent.RECOVERY_CODE_FAILED, now);
                recordLockIfNew(account, wasLocked, now);
            }
            default -> { }
        }
        return Check.valueOf(result.name());
    }

    /** OTP の秘密鍵を新しく作って返す。保存しない（確認の入力が正しいと分かるまで、登録しない）。 */
    public String beginOtpEnrollment() {
        return OtpSecret.generate(random).value();
    }

    /**
     * OTP を登録し、リカバリコードを発行する。確認の入力が正しいときだけ登録する。
     * リカバリコードの平文は、この戻り値でしか見られない（保存はハッシュのみ）。
     */
    public List<String> completeOtpEnrollment(long accountId, String secret, String confirmationCode) {
        Instant now = now();
        Account account = loadForUpdate(accountId);
        try {
            account.enrollOtp(new OtpSecret(secret), confirmationCode, now);
        } catch (DomainViolation e) {
            throw new AccountViolation(e.field(), e.getMessage());
        }
        List<String> codes = newRecoveryCodes();
        account.issueRecoveryCodes(codes, hasher);
        accounts.update(account);
        audit.record(accountId, AuditEvent.OTP_ENROLLED, now);
        return codes;
    }

    /** ロックを解除する（経営者の操作）。 */
    public void unlock(long accountId) {
        Account account = loadForUpdate(accountId);
        account.unlock();
        accounts.update(account);
        audit.record(accountId, AuditEvent.ACCOUNT_UNLOCKED, now());
    }

    /** OTP をリセットする（認証アプリを失ったとき。経営者の操作）。次のログインで登録し直す。 */
    public void resetOtp(long accountId) {
        Account account = loadForUpdate(accountId);
        account.resetOtp();
        accounts.update(account);
        audit.record(accountId, AuditEvent.OTP_RESET, now());
    }

    public void recordLogout(long accountId) {
        audit.record(accountId, AuditEvent.LOGOUT, now());
    }

    @Transactional(readOnly = true)
    public List<AccountSummary> list() {
        Instant now = now();
        return accounts.findAll().stream()
                .map(a -> new AccountSummary(a.id().value(), a.loginId().value(), a.role(), a.otpEnabled(),
                        a.isLocked(now)))
                .toList();
    }

    private void recordLockIfNew(Account account, boolean wasLocked, Instant now) {
        if (!wasLocked && account.isLocked(now)) {
            audit.record(account.id().value(), AuditEvent.ACCOUNT_LOCKED, now);
        }
    }

    private Optional<Account> findForUpdate(String loginId) {
        try {
            return accounts.findByLoginIdForUpdate(new LoginId(loginId));
        } catch (DomainViolation e) {
            return Optional.empty();
        }
    }

    private Account load(long accountId) {
        return accounts.findById(new AccountId(accountId))
                .orElseThrow(() -> new AccountViolation("accountId", "アカウントが見つかりません"));
    }

    private Account loadForUpdate(long accountId) {
        return accounts.findByIdForUpdate(new AccountId(accountId))
                .orElseThrow(() -> new AccountViolation("accountId", "アカウントが見つかりません"));
    }

    private List<String> newRecoveryCodes() {
        List<String> codes = new ArrayList<>();
        for (int i = 0; i < RECOVERY_CODE_COUNT; i++) {
            StringBuilder code = new StringBuilder();
            for (int j = 0; j < 10; j++) {
                if (j == 5) {
                    code.append('-');
                }
                code.append(CODE_ALPHABET.charAt(random.nextInt(CODE_ALPHABET.length())));
            }
            codes.add(code.toString());
        }
        return codes;
    }

    private Instant now() {
        return clock.instant();
    }
}
