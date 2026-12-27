package bouquet.accounts;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * 保存場所の休止の状態（BR48.1）。1 行だけ。
 *
 * @param reason 休止の理由。今は restore-redo だけ。休止でなければ null
 */
public record ServiceState(boolean isSuspended, @Nullable String reason, Instant changedAt) {}
