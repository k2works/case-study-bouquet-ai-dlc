package bouquet.stockplanning;

/** 入れた、または消した確認用のデータの件数。 */
public record CheckDataCounts(int lots, int plannedUses, int plannedArrivals) {}
