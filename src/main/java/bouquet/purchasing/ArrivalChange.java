package bouquet.purchasing;

import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/** 入荷予定日の変更の入力（BR25.1）。version は、画面で読んだ発注の版。 */
public record ArrivalChange(
    String purchaseNumber, int version, @Nullable LocalDate expectedArrivalDate) {}
