package bouquet.purchasing;

import bouquet.purchasing.calculation.ShortageGap;
import java.util.List;

/**
 * 廃棄の見込みの増減（BR28.2）。保存しない。
 *
 * @param isAvailable 読めたとき「はい」。読めなければ、見込みだけを「読み込めませんでした」と示す（BR28.4）
 * @param change 後の合計 − 前の合計。増えれば正
 * @param increased 増える日付と本数
 */
public record WasteForecast(boolean isAvailable, int change, List<ShortageGap> increased) {
  static WasteForecast unavailable() {
    return new WasteForecast(false, 0, List.of());
  }
}
