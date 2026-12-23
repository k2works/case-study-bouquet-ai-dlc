package bouquet.purchasing;

import bouquet.purchasing.calculation.ShortageGap;
import java.util.List;

/**
 * 取り消しか入荷予定日の変更の影響（BR23.4、BR25.2）。保存しない。
 *
 * @param isAvailable 読めたとき「はい」。読めなくても、確定はできる
 * @param newShortages 新しく生じる不足と、増える不足の増えた分
 */
public record ImpactPreview(
    PurchaseOrder order,
    boolean isAvailable,
    List<ShortageGap> newShortages,
    WasteForecast waste) {}
