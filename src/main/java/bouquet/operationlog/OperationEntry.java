package bouquet.operationlog;

import bouquet.shared.Actor;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * 残された操作の記録（K3 の searchEntries）。
 *
 * @param staffId 操作した担当者。この PC の命令による記録では null
 * @param personalContent 個人情報。初めからないか、消された後は null
 * @param isAnonymized 個人情報が消されたか
 */
public record OperationEntry(
    String entryId,
    Instant occurredAt,
    Actor.Kind actorKind,
    @Nullable String staffId,
    String operationKind,
    String targetKind,
    String targetId,
    @Nullable String orderNumber,
    @Nullable String customerId,
    String content,
    @Nullable String personalContent,
    boolean isAnonymized) {}
