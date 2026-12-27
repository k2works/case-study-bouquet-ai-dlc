package bouquet.privacy;

/**
 * 期限の消去で消した件数。注文番号は含めない。
 *
 * @param orders 消した受注の件数
 * @param entries 個人情報を消した操作の記録の件数
 * @param chunks 区切りの数
 */
public record RetentionCounts(int orders, int entries, int chunks) {}
