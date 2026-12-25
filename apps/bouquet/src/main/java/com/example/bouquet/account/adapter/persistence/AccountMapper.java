package com.example.bouquet.account.adapter.persistence;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface AccountMapper {

    String COLUMNS = "account_id, login_id, password_hash, role, otp_secret_encrypted, otp_enabled, "
            + "last_otp_step, failed_count, locked_until, version";

    @Insert("INSERT INTO acc_account (login_id, password_hash, role) VALUES (#{loginId}, #{passwordHash}, #{role})")
    @Options(useGeneratedKeys = true, keyProperty = "accountId", keyColumn = "account_id")
    void insert(AccountRow row);

    @Select("SELECT " + COLUMNS + " FROM acc_account WHERE account_id = #{id}")
    AccountRow selectById(long id);

    @Select("SELECT " + COLUMNS + " FROM acc_account WHERE account_id = #{id} FOR UPDATE")
    AccountRow selectByIdForUpdate(long id);

    @Select("SELECT " + COLUMNS + " FROM acc_account WHERE login_id = #{loginId}")
    AccountRow selectByLoginId(String loginId);

    @Select("SELECT " + COLUMNS + " FROM acc_account WHERE login_id = #{loginId} FOR UPDATE")
    AccountRow selectByLoginIdForUpdate(String loginId);

    @Select("SELECT " + COLUMNS + " FROM acc_account ORDER BY login_id")
    List<AccountRow> selectAll();

    @Select("SELECT COUNT(*) FROM acc_account WHERE login_id = #{loginId}")
    int countByLoginId(String loginId);

    @Update("UPDATE acc_account SET otp_secret_encrypted = #{otpSecretEncrypted}, otp_enabled = #{otpEnabled}, "
            + "last_otp_step = #{lastOtpStep}, failed_count = #{failedCount}, locked_until = #{lockedUntil}, "
            + "version = version + 1 WHERE account_id = #{accountId} AND version = #{version}")
    int update(AccountRow row);

    @Select("SELECT code_hash, used_at FROM acc_recovery_code WHERE account_id = #{accountId} "
            + "ORDER BY recovery_code_id")
    List<RecoveryCodeRow> selectRecoveryCodes(long accountId);

    @Delete("DELETE FROM acc_recovery_code WHERE account_id = #{accountId}")
    void deleteRecoveryCodes(long accountId);

    @Insert("INSERT INTO acc_recovery_code (account_id, code_hash, used_at) "
            + "VALUES (#{accountId}, #{codeHash}, #{usedAt})")
    void insertRecoveryCode(@Param("accountId") long accountId, @Param("codeHash") String codeHash,
                            @Param("usedAt") LocalDateTime usedAt);

    @Insert("INSERT INTO acc_audit_log (account_id, event, occurred_at) VALUES (#{accountId}, #{event}, #{occurredAt})")
    void insertAudit(AuditLogRow row);

    @Select("SELECT account_id, event, occurred_at FROM acc_audit_log ORDER BY audit_log_id DESC LIMIT #{limit}")
    List<AuditLogRow> selectRecentAudit(int limit);
}
