package bouquet.shared;

import java.util.List;
import java.util.function.IntFunction;

/** 長い一覧の 1 ページ（K1、BR1.8）。 */
public record Page<T>(List<T> items, int total, int offset, int limit) {
  /** 一覧の 1 ページの件数。 */
  public static final int SIZE = 50;

  /**
   * 決まった件数ごとに読む。ない番号のページを頼まれたら、最後のページを返す。
   *
   * @param number 1 から始まるページの番号
   * @param total 全部の件数
   * @param load offset を受け取り、そこから 1 ページ分を読む
   */
  public static <T> Page<T> load(int number, int total, IntFunction<List<T>> load) {
    var last = Math.max(1, (total + SIZE - 1) / SIZE);
    var offset = (Math.clamp(number, 1, last) - 1) * SIZE;
    return new Page<>(load.apply(offset), total, offset, SIZE);
  }

  /** 1 から始まるページの番号。 */
  public int number() {
    return offset / limit + 1;
  }

  public boolean hasPrevious() {
    return offset > 0;
  }

  public boolean hasNext() {
    return offset + limit < total;
  }

  /** ページ分けの部品を出すか。 */
  public boolean isDivided() {
    return total > limit;
  }
}
