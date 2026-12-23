package bouquet.stockplanning;

import java.time.LocalDate;

/** 使用予定（K5、K6）。受注の単品ごとに 1 つ。 */
public record PlannedUse(String orderNumber, String itemCode, LocalDate shipDate, int quantity) {}
