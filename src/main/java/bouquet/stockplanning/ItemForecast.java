package bouquet.stockplanning;

import bouquet.catalog.Item;
import bouquet.stockplanning.calculation.DayForecast;
import java.util.List;

/**
 * 1 つの単品の、日別の在庫予定（K5 の getForecast）。
 *
 * @param item 計算に使ったのと同じ時点の単品
 * @param expiredUnrecorded 期限を過ぎ、廃棄が記録されていない本数
 * @param containsCheckData 確認用のデータを含むか
 */
public record ItemForecast(
    Item item, int expiredUnrecorded, boolean containsCheckData, List<DayForecast> days) {}
