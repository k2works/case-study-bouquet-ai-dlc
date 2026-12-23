package bouquet.stockplanning.calculation;

import java.math.BigDecimal;
import java.math.RoundingMode;
import org.jspecify.annotations.Nullable;

/** 廃棄率の計算（BR16）。保存を知らない。 */
public final class DisposalRates {
  private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

  private DisposalRates() {}

  /**
   * 廃棄本数を入荷本数で割った百分率を、小数 1 桁で返す。四捨五入は、5 を切り上げる。
   *
   * <p>期間より前に入荷した分の廃棄も数えるため、100% を超えることがある（BR16.1）。
   *
   * @return 入荷が 0 本なら null（BR16.2）
   */
  public static @Nullable BigDecimal rate(int receivedQuantity, int disposedQuantity) {
    if (receivedQuantity <= 0) {
      return null;
    }
    return BigDecimal.valueOf(disposedQuantity)
        .multiply(HUNDRED)
        .divide(BigDecimal.valueOf(receivedQuantity), 1, RoundingMode.HALF_UP);
  }
}
