package bouquet.privacy.calculation;

import java.time.Instant;
import java.util.List;

/**
 * 残っている控えの様子。
 *
 * @param readable 控えの置き場所を読めたか
 * @param createdAt 残っている控えを作った時刻
 */
public record KeptBackups(boolean readable, List<Instant> createdAt) {}
