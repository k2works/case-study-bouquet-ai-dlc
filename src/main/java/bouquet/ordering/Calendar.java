package bouquet.ordering;

import java.time.LocalDate;
import java.util.List;

/**
 * 商品 1 つの、届け日ごとの暦（C2、BR30.1）。単品の名前、日付ごとの本数、使用予定は含めない。
 *
 * @param isComputed 計算できたか。できなかったときは days が空で、日付を選べる形にしない
 */
public record Calendar(String productCode, List<Day> days, boolean isComputed) {

  /**
   * 届け日 1 日。
   *
   * @param reason 選べない日の理由（一言）。選べる日は空
   */
  public record Day(LocalDate deliveryDate, boolean isAvailable, String reason) {}

  static final String NOT_AVAILABLE = "材料の都合で、お受けできません。";

  /** 計算できなかった暦。 */
  public static Calendar notComputed(String productCode) {
    return new Calendar(productCode, List.of(), false);
  }
}
