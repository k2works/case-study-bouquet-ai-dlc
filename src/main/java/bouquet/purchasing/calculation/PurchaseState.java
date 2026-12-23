package bouquet.purchasing.calculation;

import java.time.LocalDate;

/**
 * 画面に示す発注の状態（BR23.1）。保存するのは pending、received、cancelled の 3 つで、未入荷は読むたびに決める。
 *
 * <p>色だけに頼らず、文字と記号で見分けられるようにする（NFR11.8）。
 */
public enum PurchaseState {
  PENDING("入荷待ち", "…"),
  OVERDUE("未入荷", "!"),
  RECEIVED("入荷済み", "✓"),
  CANCELLED("取り消し", "×");

  private final String label;
  private final String mark;

  PurchaseState(String label, String mark) {
    this.label = label;
    this.mark = mark;
  }

  /** 保存した状態と入荷予定日、今日から決める。入荷予定日の当日は、まだ入荷待ち。 */
  public static PurchaseState of(String stored, LocalDate expectedArrivalDate, LocalDate today) {
    return switch (stored) {
      case "pending" -> expectedArrivalDate.isBefore(today) ? OVERDUE : PENDING;
      case "received" -> RECEIVED;
      case "cancelled" -> CANCELLED;
      default -> throw new IllegalArgumentException("知らない状態です: " + stored);
    };
  }

  public String label() {
    return label;
  }

  public String mark() {
    return mark;
  }

  /** 入荷か取り消しができる状態か。 */
  public boolean isOpen() {
    return this == PENDING || this == OVERDUE;
  }
}
