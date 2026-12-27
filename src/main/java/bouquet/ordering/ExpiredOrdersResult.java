package bouquet.ordering;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 期限の消去の 1 回分の結果。
 *
 * @param orderNumbers 今回消した注文番号（前に消したものは含まない）
 * @param next limit まで消したときだけ、最後の注文番号。続きがあるかもしれない印。それ以外は null
 */
public record ExpiredOrdersResult(List<String> orderNumbers, @Nullable String next) {}
