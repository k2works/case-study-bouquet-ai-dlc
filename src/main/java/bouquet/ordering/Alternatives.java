package bouquet.ordering;

import java.time.LocalDate;
import java.util.List;

/**
 * 確定のときに受けられなかった日の、案内（BR31.4）。単品と本数は含めない。
 *
 * @param deliveryDates 選んだ日に近い順の、受けられる届け日。最大 3 つ
 * @param isCalculated 案内の計算ができたか。できなかったときは、日付の案内だけが欠ける
 */
public record Alternatives(List<LocalDate> deliveryDates, boolean isCalculated) {}
