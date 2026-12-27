package bouquet.privacy;

import java.time.LocalDate;

/**
 * S9 の上に示す、途中で止まっている求めの 1 行。氏名を持たない（得意先の番号と求めた日だけ）。
 *
 * @param customerId 得意先の番号
 * @param requestedOn 求めを記録した日（日本時間）
 */
public record StalledErasureRow(String customerId, LocalDate requestedOn) {}
