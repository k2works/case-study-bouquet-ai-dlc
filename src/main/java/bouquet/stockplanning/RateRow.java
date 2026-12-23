package bouquet.stockplanning;

import java.math.BigDecimal;
import org.jspecify.annotations.Nullable;

/**
 * 廃棄率の 1 行（S3-4）。
 *
 * @param itemCode 全体の行では null
 * @param rate 入荷が 0 本のときは null。小数 1 桁の百分率
 */
public record RateRow(
    @Nullable String itemCode,
    String name,
    int receivedQuantity,
    int disposedQuantity,
    @Nullable BigDecimal rate) {}
