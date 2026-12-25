package com.example.bouquet.account.domain.model.account;

import com.example.bouquet.account.domain.model.DomainViolation;
import org.jmolecules.ddd.annotation.AggregateRoot;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * アカウント
 *
 * <p>ログイン ID、パスワードのハッシュ、ロール、OTP の秘密鍵、リカバリコードを持つ。パスワードと OTP の
 * 二段階で認証する（ADR-0007）。失敗が {@value #MAX_FAILURES} 回続くと {@code LOCK_MINUTES} 分ロックする。
 * 使った OTP のステップは記録し、同じ（またはより古い）ステップを再び受け付けない。
 */
@AggregateRoot
public class Account {

    static final int MAX_FAILURES = 5;
    static final Duration LOCK_DURATION = Duration.ofMinutes(15);

    /** パスワードの確認の結果。 */
    public enum PasswordResult { OK, WRONG, LOCKED }

    /** OTP の確認の結果。 */
    public enum OtpResult { OK, WRONG, LOCKED, NOT_ENROLLED }

    /** リカバリコードの確認の結果。 */
    public enum RecoveryResult { OK, WRONG, LOCKED }

    private final AccountId id;
    private final LoginId loginId;
    private final PasswordHash passwordHash;
    private final Role role;
    private final long version;
    private OtpSecret otpSecret;
    private boolean otpEnabled;
    private long lastOtpStep;
    private int failedCount;
    private Instant lockedUntil;
    private List<RecoveryCode> recoveryCodes;

    private Account(AccountId id, LoginId loginId, PasswordHash passwordHash, Role role, OtpSecret otpSecret,
                    boolean otpEnabled, long lastOtpStep, int failedCount, Instant lockedUntil,
                    List<RecoveryCode> recoveryCodes, long version) {
        this.id = id;
        this.loginId = loginId;
        this.passwordHash = passwordHash;
        this.role = role;
        this.otpSecret = otpSecret;
        this.otpEnabled = otpEnabled;
        this.lastOtpStep = lastOtpStep;
        this.failedCount = failedCount;
        this.lockedUntil = lockedUntil;
        this.recoveryCodes = new ArrayList<>(recoveryCodes);
        this.version = version;
    }

    /** アカウントを登録する。パスワードの方針を満たさなければ {@link DomainViolation}。OTP は未登録。 */
    public static Account register(LoginId loginId, String rawPassword, Role role, PasswordHasher hasher) {
        PasswordPolicy.check(rawPassword, loginId);
        if (role == null) {
            throw new DomainViolation("role", "ロールを指定してください");
        }
        return new Account(null, loginId, new PasswordHash(hasher.hash(rawPassword)), role, null, false, 0, 0,
                null, List.of(), 0);
    }

    /** 保存されたアカウントを復元する。 */
    public static Account restore(AccountId id, LoginId loginId, PasswordHash passwordHash, Role role,
                                  OtpSecret otpSecret, boolean otpEnabled, long lastOtpStep, int failedCount,
                                  Instant lockedUntil, List<RecoveryCode> recoveryCodes, long version) {
        return new Account(id, loginId, passwordHash, role, otpSecret, otpEnabled, lastOtpStep, failedCount,
                lockedUntil, recoveryCodes, version);
    }

    /** 採番された ID を持つアカウントを返す。 */
    public Account withId(AccountId newId) {
        return new Account(newId, loginId, passwordHash, role, otpSecret, otpEnabled, lastOtpStep, failedCount,
                lockedUntil, recoveryCodes, version);
    }

    public boolean isLocked(Instant now) {
        return lockedUntil != null && now.isBefore(lockedUntil);
    }

    /** パスワードを確認する。誤りは失敗として数える。ロック中は、正しくても確認しない。 */
    public PasswordResult verifyPassword(String raw, PasswordHasher hasher, Instant now) {
        if (isLocked(now)) {
            return PasswordResult.LOCKED;
        }
        if (raw != null && hasher.matches(raw, passwordHash.value())) {
            return PasswordResult.OK;
        }
        recordFailure(now);
        return PasswordResult.WRONG;
    }

    /** OTP を確認する。成功すると、失敗の回数を戻し、使ったステップを記録する。 */
    public OtpResult verifyOtp(String code, Instant now) {
        if (isLocked(now)) {
            return OtpResult.LOCKED;
        }
        if (!otpEnabled || otpSecret == null) {
            return OtpResult.NOT_ENROLLED;
        }
        Optional<Long> step = Totp.match(otpSecret, code, now);
        if (step.isEmpty() || step.get() <= lastOtpStep) {
            recordFailure(now);
            return OtpResult.WRONG;
        }
        lastOtpStep = step.get();
        succeed();
        return OtpResult.OK;
    }

    /** リカバリコードで認証する。使ったコードは再び使えない。 */
    public RecoveryResult useRecoveryCode(String raw, PasswordHasher hasher, Instant now) {
        if (isLocked(now)) {
            return RecoveryResult.LOCKED;
        }
        if (raw != null) {
            for (int i = 0; i < recoveryCodes.size(); i++) {
                RecoveryCode code = recoveryCodes.get(i);
                if (!code.isUsed() && hasher.matches(raw, code.hash())) {
                    recoveryCodes.set(i, new RecoveryCode(code.hash(), now));
                    succeed();
                    return RecoveryResult.OK;
                }
            }
        }
        recordFailure(now);
        return RecoveryResult.WRONG;
    }

    /** OTP を登録する。確認の入力が現在の OTP と一致したときだけ有効にする。登録済みなら登録し直せない。 */
    public void enrollOtp(OtpSecret secret, String confirmationCode, Instant now) {
        if (otpEnabled) {
            throw new DomainViolation("otp", "OTP はすでに登録されています");
        }
        Optional<Long> step = Totp.match(secret, confirmationCode, now);
        if (step.isEmpty()) {
            throw new DomainViolation("otp", "OTP が正しくありません。認証アプリの表示を確認してください");
        }
        this.otpSecret = secret;
        this.otpEnabled = true;
        this.lastOtpStep = step.get();
    }

    /** リカバリコードを発行し直す（以前のコードは無効になる）。 */
    public void issueRecoveryCodes(List<String> rawCodes, PasswordHasher hasher) {
        this.recoveryCodes = new ArrayList<>(rawCodes.stream()
                .map(raw -> new RecoveryCode(hasher.hash(raw), null)).toList());
    }

    /** OTP をリセットする（認証アプリを失ったとき。スタッフの操作）。秘密鍵とリカバリコードを消す。 */
    public void resetOtp() {
        this.otpSecret = null;
        this.otpEnabled = false;
        this.lastOtpStep = 0;
        this.recoveryCodes = new ArrayList<>();
    }

    /** ロックを解除する（経営者の操作）。 */
    public void unlock() {
        this.failedCount = 0;
        this.lockedUntil = null;
    }

    private void recordFailure(Instant now) {
        failedCount++;
        if (failedCount >= MAX_FAILURES) {
            lockedUntil = now.plus(LOCK_DURATION);
            failedCount = 0;
        }
    }

    private void succeed() {
        failedCount = 0;
        lockedUntil = null;
    }

    public AccountId id() {
        return id;
    }

    public LoginId loginId() {
        return loginId;
    }

    public PasswordHash passwordHash() {
        return passwordHash;
    }

    public Role role() {
        return role;
    }

    public OtpSecret otpSecret() {
        return otpSecret;
    }

    public boolean otpEnabled() {
        return otpEnabled;
    }

    public long lastOtpStep() {
        return lastOtpStep;
    }

    public int failedCount() {
        return failedCount;
    }

    public Instant lockedUntil() {
        return lockedUntil;
    }

    public List<RecoveryCode> recoveryCodes() {
        return List.copyOf(recoveryCodes);
    }

    public long version() {
        return version;
    }

    @Override
    public String toString() {
        return "Account[" + loginId.value() + ", " + role + "]";
    }
}
