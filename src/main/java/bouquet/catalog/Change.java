package bouquet.catalog;

/**
 * 変更を保存した結果。
 *
 * @param value 保存した後の値
 * @param isChanged 値が同じで、何も変えなかったときは「いいえ」（BR1.6）
 */
public record Change<T>(T value, boolean isChanged) {}
