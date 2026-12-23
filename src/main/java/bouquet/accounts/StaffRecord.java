package bouquet.accounts;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * 管理者に見せる担当者（S10）。パスワードの情報は含めない。
 *
 * @param updatedBy 最後に変えた担当者。この PC の命令で変えたか、まだ変えていなければ null
 */
public record StaffRecord(
    String staffId,
    String name,
    boolean isAdmin,
    boolean isActive,
    int version,
    @Nullable String updatedBy,
    @Nullable Instant updatedAt) {}
