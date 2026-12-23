package bouquet.operationlog;

import bouquet.shared.Actor;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/**
 * 操作の記録を探す条件（K3 の searchEntries）。すべてに当てはまるものを探す。null は「すべて」とする。
 *
 * @param from 始めの日。日本時間の 0 時から
 * @param to 終わりの日。日本時間のその日の終わりまで
 * @param actorKind SYSTEM なら、この PC の命令による記録だけ
 */
public record EntrySearch(
    LocalDate from,
    LocalDate to,
    @Nullable String staffId,
    Actor.@Nullable Kind actorKind,
    @Nullable String operationKind) {}
