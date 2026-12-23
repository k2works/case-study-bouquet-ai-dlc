package bouquet.purchasing;

import bouquet.purchasing.calculation.ShortageGap;
import java.util.List;

/**
 * 入荷の前後の不足の比べ（BR24.5）。
 *
 * @param isComparable 比べられたとき「はい」。比べられないときは「比べられません」と示す
 * @param reason 比べられないときの理由（missing、invalid、read-failed）
 * @param added 新しく生じた不足と、増えた不足の増えた分
 */
public record ShortageComparison(boolean isComparable, String reason, List<ShortageGap> added) {}
