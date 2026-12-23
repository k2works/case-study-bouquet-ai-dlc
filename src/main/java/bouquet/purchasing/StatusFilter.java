package bouquet.purchasing;

import java.util.Arrays;
import java.util.Optional;

/** 一覧の状態の絞り込み。入荷待ちと未入荷は、保存した状態が同じで、入荷予定日が今日より前かで分ける。 */
public enum StatusFilter {
  ALL("all", "すべて"),
  /** 入荷待ちと未入荷を合わせたもの。入荷の画面（S5）が使う。 */
  OPEN("open", "入荷待ちと未入荷"),
  PENDING("pending", "入荷待ち"),
  OVERDUE("overdue", "未入荷"),
  RECEIVED("received", "入荷済み"),
  CANCELLED("cancelled", "取り消し");

  private final String code;
  private final String label;

  StatusFilter(String code, String label) {
    this.code = code;
    this.label = label;
  }

  public String code() {
    return code;
  }

  public String label() {
    return label;
  }

  /** 知らない値は、ない。 */
  public static Optional<StatusFilter> of(String code) {
    return Arrays.stream(values()).filter(one -> one.code.equals(code)).findFirst();
  }
}
